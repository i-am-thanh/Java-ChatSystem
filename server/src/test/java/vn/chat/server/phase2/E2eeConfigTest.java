package vn.chat.server.phase2;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.chat.server.config.AppConfig;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class E2eeConfigTest {
    @TempDir Path dir;
    @Test void fileOptInDefaultOffAndExplicitJvmOverride()throws Exception{
        String original=System.getProperty("chat.e2ee.enabled");
        try{
            System.clearProperty("chat.e2ee.enabled");Path file=dir.resolve("config.properties");
            Files.writeString(file,"");assertFalse(AppConfig.load(file).e2eeEnabled());
            Files.writeString(file,"e2ee.server.enabled=true\n");assertTrue(AppConfig.load(file).e2eeEnabled());
            System.setProperty("chat.e2ee.enabled","false");assertFalse(AppConfig.load(file).e2eeEnabled());
            System.setProperty("chat.e2ee.enabled","true");Files.writeString(file,"e2ee.server.enabled=false\n");assertTrue(AppConfig.load(file).e2eeEnabled());
            System.clearProperty("chat.e2ee.enabled");Files.writeString(file,"e2ee.server.enabled=typo\n");assertThrows(IllegalStateException.class,()->AppConfig.load(file).e2eeEnabled());
        }finally{if(original==null)System.clearProperty("chat.e2ee.enabled");else System.setProperty("chat.e2ee.enabled",original);}
    }
}
