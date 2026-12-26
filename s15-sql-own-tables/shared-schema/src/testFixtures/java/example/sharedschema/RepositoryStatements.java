package example.sharedschema;

import static java.util.stream.Collectors.joining;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContext;
import org.springframework.core.ResolvableType;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.core.support.AbstractRepositoryMetadata;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterUtils;

/**
 * Checks every statement of the Spring Data JDBC repositories in a test context without running it.
 * Import it into a data test and call {@link #check}. It calls each repository method once with
 * placeholder arguments, records the SQL instead of running it, and has the database prepare each
 * statement. A table that the database does not have fails the check.
 */
public class RepositoryStatements implements BeanPostProcessor {

    /** One recorded statement: the repository method that made it, and its SQL with named parameters. */
    public record Statement(String method, String sql) {
    }

    private List<Statement> recorded;
    private String calling;

    /** Puts the recording stand-in in front of the JDBC template that the repositories use. */
    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        return bean instanceof NamedParameterJdbcTemplate ? standIn(bean) : bean;
    }

    private Object standIn(Object template) {
        var proxy = new ProxyFactory(template);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice((MethodInterceptor) this::recordOrProceed);
        return proxy.getProxy();
    }

    private Object recordOrProceed(MethodInvocation call) throws Throwable {
        if (recorded == null) {
            return call.proceed();
        }
        // Some statements go through the plain JdbcTemplate underneath, so that one is recorded too.
        if (JdbcOperations.class.isAssignableFrom(call.getMethod().getReturnType())) {
            return standIn(call.proceed());
        }
        if (call.getArguments().length == 0 || !(call.getArguments()[0] instanceof String sql)) {
            return call.proceed();
        }
        recorded.add(new Statement(calling, sql));
        Class<?> returns = call.getMethod().getReturnType();
        if (returns == int.class) {
            return 1;
        }
        if (returns == int[].class) {
            var batch = (Object[]) call.getArguments()[1];
            var rows = new int[batch.length];
            Arrays.fill(rows, 1);
            return rows;
        }
        if (returns == List.class) {
            return List.of();
        }
        if (returns == Stream.class) {
            return Stream.empty();
        }
        // queryForObject for a count or an exists
        var last = call.getArguments()[call.getArguments().length - 1];
        return last == Long.class ? Long.valueOf(0) : last == Boolean.class ? Boolean.FALSE : null;
    }

    /**
     * Records the statements of every repository method, then prepares each one.
     *
     * @return the recorded statements
     * @throws AssertionError with one line for each method that could not be checked or has a
     *         statement that the database rejects
     */
    public List<Statement> check(ApplicationContext context) {
        var repositories = context.getBeansOfType(Repository.class).values();
        if (repositories.isEmpty()) {
            throw new AssertionError("no Spring Data repository in this context, so nothing was checked");
        }
        var failures = new ArrayList<String>();
        var statements = new ArrayList<Statement>();
        for (Repository<?, ?> repository : repositories) {
            Class<?> type = Arrays.stream(repository.getClass().getInterfaces())
                    .filter(Repository.class::isAssignableFrom).findFirst().orElseThrow();
            var methods = Arrays.stream(type.getMethods())
                    .filter(method -> !method.isDefault() && !method.isBridge())
                    .sorted(Comparator.comparing(Method::toString))
                    .toList();
            for (Method method : methods) {
                record(repository, type, method, statements, failures);
            }
        }
        prepare(context.getBean(DataSource.class), statements, failures);
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.stream().sorted().distinct().collect(joining("\n")));
        }
        return statements;
    }

    private void record(Object repository, Class<?> type, Method method, List<Statement> statements,
            List<String> failures) {
        calling = type.getSimpleName() + "." + method.getName();
        var arguments = Arrays.stream(method.getGenericParameterTypes())
                .map(parameter -> placeholder(parameter, type))
                .toArray();
        recorded = new ArrayList<>();
        try {
            method.setAccessible(true);
            method.invoke(repository, arguments);
            if (recorded.isEmpty()) {
                failures.add(calling + ": no statement recorded");
            }
        }
        catch (InvocationTargetException e) {
            // Statements after the failing point were never made, so the method counts as unchecked.
            failures.add(calling + ": could not record its statements: " + e.getCause());
        }
        catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
        finally {
            statements.addAll(recorded);
            recorded = null;
        }
    }

    private static void prepare(DataSource dataSource, List<Statement> statements, List<String> failures) {
        try (Connection connection = dataSource.getConnection()) {
            for (Statement statement : statements) {
                var sql = NamedParameterUtils.substituteNamedParameters(
                        NamedParameterUtils.parseSqlStatement(statement.sql()), null);
                try (PreparedStatement prepared = connection.prepareStatement(sql)) {
                    prepared.getParameterMetaData(); // the driver asks the server to parse the statement
                }
                catch (SQLException e) {
                    failures.add(statement.method() + ": " + e.getMessage().lines().findFirst().orElseThrow());
                }
            }
        }
        catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    /** An argument of the declared type. Its value never reaches the database. */
    private static Object placeholder(Type type, Class<?> repository) {
        Class<?> raw = rawClass(type, repository);
        if (raw == long.class || raw == Long.class) {
            return 1L;
        }
        if (raw == int.class || raw == Integer.class) {
            return 1;
        }
        if (raw == String.class) {
            return "x";
        }
        if (raw == Iterable.class || raw == List.class) {
            return List.of(placeholder(((ParameterizedType) type).getActualTypeArguments()[0], repository));
        }
        if (raw.isRecord()) {
            return record(raw, repository);
        }
        throw new AssertionError("no placeholder for " + raw.getName() + " in " + repository.getSimpleName()
                + ": add one to RepositoryStatements");
    }

    private static Object record(Class<?> type, Class<?> repository) {
        var components = type.getRecordComponents();
        try {
            var constructor = type.getDeclaredConstructor(
                    Arrays.stream(components).map(RecordComponent::getType).toArray(Class[]::new));
            constructor.setAccessible(true);
            return constructor.newInstance(Arrays.stream(components)
                    .map(component -> placeholder(component.getGenericType(), repository))
                    .toArray());
        }
        catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Class<?> rawClass(Type type, Class<?> repository) {
        return switch (type) {
            case Class<?> plain -> plain;
            case ParameterizedType generic -> (Class<?>) generic.getRawType();
            case WildcardType wildcard -> rawClass(wildcard.getUpperBounds()[0], repository);
            // <S extends T> on a method: take the bound.
            case TypeVariable<?> variable when variable.getGenericDeclaration() instanceof Method ->
                    rawClass(variable.getBounds()[0], repository);
            // T and ID of an inherited method: the repository interface names them.
            case TypeVariable<?> variable when variable.getName().equals("T") ->
                    AbstractRepositoryMetadata.getMetadata(repository.asSubclass(Repository.class)).getDomainType();
            case TypeVariable<?> variable when variable.getName().equals("ID") ->
                    AbstractRepositoryMetadata.getMetadata(repository.asSubclass(Repository.class)).getIdType();
            default -> ResolvableType.forType(type).toClass();
        };
    }
}
