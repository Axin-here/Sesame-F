package io.github.daqinshihuang.sesame.ui;

import org.json.JSONObject;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ConfigPushDiffTest {
    @Test public void sixFilesThenNoChangeThenOneEdit() throws Exception {
        JSONObject files = new JSONObject();
        for (String path : new String[]{"appConfig.json","config_v2.json","config_common.json",
                "global_config_v2.json","config/123/config_v2.json","config/456/config_v2.json"}) {
            files.put(path, "{}");
        }
        String original = files.toString();
        Map<String,String> confirmed = new HashMap<>();
        Map<String,String> sent = ConfigPushDiff.changed(files, confirmed);
        assertEquals(6, sent.size());
        assertEquals(6, ConfigPushDiff.changed(new JSONObject(original), confirmed).size());
        confirmed.putAll(sent);
        assertTrue(ConfigPushDiff.changed(files, confirmed).isEmpty());
        assertEquals(0, files.length());
        files = new JSONObject(original).put("config/123/config_v2.json", "{\"enabled\":true}");
        assertEquals(1, ConfigPushDiff.changed(files, confirmed).size());
        assertEquals(1, files.length());
        assertTrue(files.has("config/123/config_v2.json"));
    }
    @Test public void excludesOfficialFilesBackupsAndTraversal() {
        for (String path : new String[]{"../sesame-F/appConfig.json","bak/config_v2.json",
                "sesame-F/config_v2.json","config/../config_v2.json","http_token.txt","/appConfig.json"}) {
            assertFalse(ConfigPushDiff.allowed(path));
        }
    }
}
