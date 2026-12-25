package example.generator;

import java.util.List;

import com.sun.codemodel.JDefinedClass;
import com.sun.codemodel.JExpr;
import com.sun.codemodel.JOp;
import org.jsonschema2pojo.rules.Rule;
import org.jsonschema2pojo.rules.RuleFactory;

/**
 * The generator's own rules, with two changes to every constructor it writes: the constructor without parameters
 * is private, and a constructor copies each list it is given, a missing list becoming an empty one.
 */
public class ImmutableEventsRuleFactory extends RuleFactory {

    @Override
    public Rule<JDefinedClass, JDefinedClass> getConstructorRule() {
        Rule<JDefinedClass, JDefinedClass> constructors = super.getConstructorRule();
        return (nodeName, node, parent, type, schema) -> {
            constructors.apply(nodeName, node, parent, type, schema);
            var list = type.owner().ref(List.class);
            type.constructors().forEachRemaining(constructor -> {
                if (constructor.params().isEmpty()) {
                    constructor.mods().setPrivate();
                    return;
                }
                // Replaces each list parameter with its copy right after super(), before the fields are set.
                constructor.body().pos(1);
                constructor.params().stream().filter(param -> param.type().erasure().equals(list)).forEach(param ->
                        constructor.body().assign(param, JOp.cond(param.eq(JExpr._null()),
                                list.staticInvoke("of"), list.staticInvoke("copyOf").arg(param))));
            });
            return type;
        };
    }
}
