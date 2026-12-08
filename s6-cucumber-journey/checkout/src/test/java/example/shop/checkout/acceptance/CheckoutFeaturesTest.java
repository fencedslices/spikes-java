package example.shop.checkout.acceptance;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/** Checkout's own features, against checkout started alone. */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features/checkout")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "example.shop.checkout.acceptance,example.sharedschema.cucumber")
class CheckoutFeaturesTest {
}
