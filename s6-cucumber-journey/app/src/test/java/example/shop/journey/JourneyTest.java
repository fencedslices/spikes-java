package example.shop.journey;

import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.IncludeEngines;
import org.junit.platform.suite.api.SelectClasspathResource;
import org.junit.platform.suite.api.Suite;

/** Journeys across slices, against the whole application. */
@Suite
@IncludeEngines("cucumber")
@SelectClasspathResource("features/journey")
@ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "example.shop.journey,example.sharedschema.cucumber")
class JourneyTest {
}
