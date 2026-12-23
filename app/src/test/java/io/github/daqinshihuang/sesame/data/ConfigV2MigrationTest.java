package io.github.daqinshihuang.sesame.data;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.Test;

import io.github.daqinshihuang.sesame.util.JsonUtil;

public class ConfigV2MigrationTest {
    @org.junit.Test public void existingResponsesUrlRespectsExplicitChoice() {
        String old = "{\"modelFieldsMap\":{\"AnswerAI\":{\"customAIUrl\":{\"value\":\"http://localhost:8000/v1/responses/?a=1\"}}}}";
        String updated = ConfigV2.migrateAiProtocol(old);
        org.junit.Assert.assertTrue(updated.contains("\"customAIProtocol\":{\"value\":1}"));
        String manual = updated.replace("\"value\":1", "\"value\":0");
        org.junit.Assert.assertEquals(manual, ConfigV2.migrateAiProtocol(manual));
    }

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    public void copiesLegacyParcelJourneyValueAndEnableState() throws Exception {
        String legacy = "{\"modelFieldsMap\":{\"AntMember\":{"
                + "\"enable\":{\"value\":true},\"parcelJourney\":{\"value\":true}}}}";

        JsonNode migrated = mapper.readTree(ConfigV2.migrateModelConfigJson(legacy));
        JsonNode target = migrated.path("modelFieldsMap").path("ParcelJourney");

        assertTrue(target.path("parcelJourney").path("value").asBoolean());
        assertTrue(target.path("enable").path("value").asBoolean());
    }

    @Test
    public void keepsExistingStandaloneConfigurationAuthoritative() throws Exception {
        String current = "{\"modelFieldsMap\":{"
                + "\"AntMember\":{\"parcelJourney\":{\"value\":true}},"
                + "\"ParcelJourney\":{\"enable\":{\"value\":false},"
                + "\"parcelJourney\":{\"value\":false}}}}";

        JsonNode migrated = mapper.readTree(ConfigV2.migrateModelConfigJson(current));
        JsonNode target = migrated.path("modelFieldsMap").path("ParcelJourney");

        assertFalse(target.path("parcelJourney").path("value").asBoolean());
        assertFalse(target.path("enable").path("value").asBoolean());
    }

    @Test
    public void ignoresFormattingOnlyDifferences() {
        String compact = "{\"modelFieldsMap\":{\"AntFarm\":{\"enable\":{\"value\":true}}}}";
        String formatted = "{\n  \"modelFieldsMap\" : {\n    \"AntFarm\" : {\n"
                + "      \"enable\" : { \"value\" : true }\n    }\n  }\n}";

        assertTrue(JsonUtil.isSameData(compact, formatted));
    }
}
