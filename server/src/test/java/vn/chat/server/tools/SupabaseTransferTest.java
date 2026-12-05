package vn.chat.server.tools;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.chat.server.phase1.PostgresTestSupport;
import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@Timeout(60)
@EnabledIfEnvironmentVariable(named="CHAT_TEST_DB_URL",matches=".+/chatme_phase1_test")
class SupabaseTransferTest extends PostgresTestSupport {
    private Path folder,source,target,bundle;
    private static final String TARGET="jdbc:postgresql://127.0.0.1:55432/chatme_supabase_transfer_test";
    private static final Set<String> createdRoles=new HashSet<>();
    @BeforeAll static void roles()throws Exception{
        try(var c=jdbc();var st=c.createStatement()){
            for(String role:List.of("anon","authenticated"))try(var r=st.executeQuery("SELECT count(*) FROM pg_roles WHERE rolname='"+role+"'")){r.next();if(r.getInt(1)==0)createdRoles.add(role);}
            for(String role:createdRoles)st.execute("CREATE ROLE "+role+" NOLOGIN");
        }
    }
    @AfterAll static void cleanupRoles()throws Exception{try(var c=jdbc();var st=c.createStatement()){for(String role:createdRoles)st.execute("DROP ROLE "+role);}}
    @BeforeEach void filesAndTarget()throws Exception{
        folder=root.resolve(".local/supabase-transfer-test/"+UUID.randomUUID());Files.createDirectories(folder);source=folder.resolve("source.properties");target=folder.resolve("target.properties");bundle=folder.resolve("bundle");
        config(source,url);config(target,TARGET);
        try(var c=admin();var s=c.createStatement()){s.execute("DROP DATABASE IF EXISTS chatme_supabase_transfer_test WITH (FORCE)");s.execute("CREATE DATABASE chatme_supabase_transfer_test");}
    }
    @AfterEach void dropTarget()throws Exception{try(var c=admin();var s=c.createStatement()){s.execute("DROP DATABASE IF EXISTS chatme_supabase_transfer_test WITH (FORCE)");}}
    private static Connection admin()throws Exception{return DriverManager.getConnection("jdbc:postgresql://127.0.0.1:55432/postgres",System.getenv("CHAT_TEST_DB_USER"),System.getenv("CHAT_TEST_DB_PASSWORD"));}
    private static Connection destination()throws Exception{return DriverManager.getConnection(TARGET,System.getenv("CHAT_TEST_DB_USER"),System.getenv("CHAT_TEST_DB_PASSWORD"));}
    private void config(Path file,String url)throws Exception{Properties p=new Properties();p.setProperty("db.url",url);p.setProperty("db.username",System.getenv("CHAT_TEST_DB_USER"));p.setProperty("db.password",System.getenv("CHAT_TEST_DB_PASSWORD"));try(var out=Files.newBufferedWriter(file)){p.store(out,"Private migration fixture");}}
    private void transfer(String action)throws Exception{SupabaseTransfer.run(action,"--root",root.toString(),"--config",(action.equals("export")?source:target).toString(),"--bundle",bundle.toString(),"--local-verification");}
    @Test void roundTripPreservesEveryRowHashesSequencesAndBlocksDataApi()throws Exception{
        try(var c=destination();var st=c.createStatement()){
            st.execute("ALTER DEFAULT PRIVILEGES GRANT ALL ON TABLES TO anon,authenticated");st.execute("ALTER DEFAULT PRIVILEGES GRANT ALL ON SEQUENCES TO anon,authenticated");
        }
        transfer("export");transfer("import");transfer("verify");
        try(var c=destination();var s=c.createStatement();var r=s.executeQuery("SELECT count(*),bool_and(password_hash LIKE '$2%') FROM users")){r.next();assertEquals(26,r.getInt(1));assertTrue(r.getBoolean(2));}
        try(var c=destination();var s=c.createStatement();var r=s.executeQuery("SELECT has_table_privilege('anon','public.users','SELECT'),has_sequence_privilege('authenticated','public.users_id_seq','USAGE')")){r.next();assertFalse(r.getBoolean(1));assertFalse(r.getBoolean(2));}
        try(var c=destination();var s=c.createStatement()){
            s.execute("GRANT SELECT ON users TO anon");s.execute("SET ROLE anon");try(var r=s.executeQuery("SELECT count(*) FROM users")){r.next();assertEquals(0,r.getInt(1));}
        }
        try(var c=destination();var s=c.createStatement();var r=s.executeQuery("SELECT count(*) FROM pg_constraint WHERE contype='f' AND connamespace='public'::regnamespace")){r.next();assertTrue(r.getInt(1)>=15);}
    }
    @Test void nonEmptyTargetIsNeverOverwritten()throws Exception{
        transfer("export");try(var c=destination();var s=c.createStatement()){s.execute("CREATE TABLE keep_data(id int PRIMARY KEY); INSERT INTO keep_data VALUES(1)");}
        assertThrows(IllegalStateException.class,()->transfer("import"));
        try(var c=destination();var s=c.createStatement();var r=s.executeQuery("SELECT count(*) FROM keep_data")){r.next();assertEquals(1,r.getInt(1));}
    }
    @Test void failedRestoreRollsBackSchemaAndDataThenRetryWorks()throws Exception{
        transfer("export");
        try(var c=destination();var s=c.createStatement()){
            s.execute("CREATE SCHEMA extensions; CREATE FUNCTION extensions.reject_index() RETURNS event_trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'intentional restore failure'; END $$; CREATE EVENT TRIGGER reject_migration ON ddl_command_end WHEN TAG IN ('CREATE INDEX') EXECUTE FUNCTION extensions.reject_index()");
        }
        assertThrows(IOException.class,()->transfer("import"));
        try(var c=destination();var s=c.createStatement()){
            try(var r=s.executeQuery("SELECT count(*) FROM information_schema.tables WHERE table_schema='public'")){r.next();assertEquals(0,r.getInt(1));}
            s.execute("DROP EVENT TRIGGER reject_migration; DROP FUNCTION extensions.reject_index()");
        }
        transfer("import");transfer("verify");
    }
    @Test void tamperedArchiveAndChangedDataAreDetected()throws Exception{
        transfer("export");Path dump=bundle.resolve("database.dump");byte[] original=Files.readAllBytes(dump);Files.write(dump,new byte[]{1},StandardOpenOption.APPEND);
        assertThrows(IllegalStateException.class,()->transfer("import"));Files.write(dump,original);transfer("import");
        try(var c=destination();var st=c.createStatement()){st.execute("UPDATE users SET full_name='Changed after restore' WHERE id=2");}
        assertThrows(IllegalStateException.class,()->transfer("verify"));
    }
    @Test void productionGuardRejectsLoopbackTransactionPoolerAndMissingTls()throws Exception{
        var local=SupabaseTransfer.Db.load(target,root);assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.target(local,false));
        config(target,"jdbc:postgresql://aws-0-demo.pooler.supabase.com:6543/postgres?sslmode=verify-full");var transaction=SupabaseTransfer.Db.load(target,root);assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.target(transaction,false));
        config(target,"jdbc:postgresql://aws-0-demo.pooler.supabase.com:5432/postgres?sslmode=require");var unverified=SupabaseTransfer.Db.load(target,root);assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.target(unverified,false));
        assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.options(new String[]{"export","--root",root.toString(),"--bundle","docs/private-dump"}));
    }
    @Test void propertiesParsingPreservesSpecialPasswordCharactersAndRejectsCredentialsInUrl()throws Exception{
        Properties p=new Properties();try(var in=Files.newBufferedReader(target)){p.load(in);}p.setProperty("db.password","private-test\\value=:& #");try(var out=Files.newBufferedWriter(target)){p.store(out,"fixture only");}
        assertEquals("private-test\\value=:& #",SupabaseTransfer.Db.load(target,root).password);
        config(target,"jdbc:postgresql://127.0.0.1:55432/chatme_supabase_transfer_test?password=not-allowed");assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.Db.load(target,root));
        config(target,"jdbc:postgresql://postgres:private-secret%ZZ@demo.supabase.co:5432/postgres");
        var error=assertThrows(IllegalArgumentException.class,()->SupabaseTransfer.Db.load(target,root));assertFalse(error.getMessage().contains("private-secret"));
    }
}
