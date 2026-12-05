package vn.chat.server.tools;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Công cụ chuyển DB độc lập; không đổi handler/DAO hoặc cấu hình ứng dụng đang chạy. */
public final class SupabaseTransfer {
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    record Table(long rows,String sha256){}
    record Sequence(long value,boolean called){}
    record Manifest(int format,String exportedAt,int postgresMajor,String archiveSha256,
                    Map<String,Table> tables,Map<String,Sequence> sequences){}
    record Options(String action,Path root,Path config,Path pgBin,Path bundle,boolean localVerification){}

    public static void main(String[] args){
        try{run(args);}catch(Exception e){
            // SQL errors may contain a row/message/password hash: keep them out of console/AI log.
            System.err.println(e instanceof SQLException?"Không kết nối/xác minh được DB (SQLState "+((SQLException)e).getSQLState()+").":e.getMessage());
            System.exit(1);
        }
    }
    public static void run(String... args)throws Exception{
        Options o=options(args);Db db=Db.load(o.config,o.root);
        switch(o.action){
            case "export"->exportDatabase(o,db);
            case "import"->importDatabase(o,db);
            case "verify"->{target(db,o.localVerification);verify(db,manifest(o));System.out.println("PASS: số dòng, SHA-256 dữ liệu và sequence khớp bản sao lưu.");}
            default->throw new IllegalArgumentException("Action phải là export, import hoặc verify.");
        }
    }
    static Options options(String[] args){
        if(args.length==0)throw new IllegalArgumentException("Thiếu action export/import/verify.");
        Map<String,String> values=new HashMap<>();boolean local=false;
        for(int i=1;i<args.length;i++){
            if(args[i].equals("--local-verification")){local=true;continue;}
            if(!Set.of("--root","--config","--pg-bin","--bundle").contains(args[i])||i+1==args.length)throw new IllegalArgumentException("Tham số chuyển DB không hợp lệ.");
            if(values.put(args[i],args[++i])!=null)throw new IllegalArgumentException("Tham số bị lặp.");
        }
        Path root=Path.of(values.getOrDefault("--root",".")).toAbsolutePath().normalize();
        Path bundle=root.resolve(Objects.requireNonNull(values.get("--bundle"),"Thiếu --bundle.")).normalize();
        if(!bundle.startsWith(root.resolve(".local"))||bundle.equals(root.resolve(".local")))throw new IllegalArgumentException("Bundle phải nằm trong .local/ để không đưa dữ liệu vào Git.");
        Path config=root.resolve(values.getOrDefault("--config",args[0].equals("export")?"config.properties":".local/supabase.properties")).normalize();
        Path bin=root.resolve(values.getOrDefault("--pg-bin",".local/pgsql/bin")).normalize();
        return new Options(args[0],root,config,bin,bundle,local);
    }
    static final class Db {
        final String host,name,user,password,baseUrl;final int port;final Properties properties;
        private Db(URI uri,Properties file,Properties params){
            host=uri.getHost();port=uri.getPort()==-1?5432:uri.getPort();name=uri.getPath().substring(1);
            user=file.getProperty("db.username","").trim();password=file.getProperty("db.password","").trim();
            baseUrl="jdbc:"+uri.getScheme()+"://"+uri.getRawAuthority()+uri.getRawPath();properties=params;
            properties.setProperty("user",user);properties.setProperty("password",password);
            properties.setProperty("connectTimeout","10");properties.setProperty("socketTimeout","60");
        }
        static Db load(Path config,Path root)throws Exception{
            Properties file=new Properties();try(var in=Files.newBufferedReader(config,StandardCharsets.UTF_8)){file.load(in);}
            String url=file.getProperty("db.url","");
            if(!url.startsWith("jdbc:postgresql://"))throw new IllegalArgumentException("db.url phải là JDBC PostgreSQL.");
            URI uri;
            try{uri=URI.create(url.substring(5));}catch(IllegalArgumentException e){throw new IllegalArgumentException("JDBC URL không hợp lệ; không đặt mật khẩu trong URL.");}
            if(uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null||uri.getPath()==null||!uri.getPath().matches("/[A-Za-z0-9_]+"))throw new IllegalArgumentException("JDBC URL không hợp lệ; mật khẩu phải nằm riêng trong db.password.");
            Properties params=new Properties();
            if(uri.getRawQuery()!=null)for(String pair:uri.getRawQuery().split("&")){
                String[] pieces=pair.split("=",2);String key=decode(pieces[0]);
                if(pieces.length!=2||!Set.of("sslmode","sslrootcert","currentSchema","connectTimeout","socketTimeout","ApplicationName").contains(key)||params.containsKey(key))throw new IllegalArgumentException("Tham số JDBC ngoài danh sách hỗ trợ hoặc bị lặp.");
                params.setProperty(key,decode(pieces[1]));
            }
            if(params.containsKey("currentSchema")&&!params.getProperty("currentSchema").equals("public"))throw new IllegalArgumentException("Công cụ chuyển schema public của dự án.");
            if(params.containsKey("sslrootcert"))params.setProperty("sslrootcert",root.resolve(params.getProperty("sslrootcert")).toAbsolutePath().normalize().toString());
            Db db=new Db(uri,file,params);
            if(db.user.isBlank()||db.password.isBlank()||db.password.equals("CHANGE_ME"))throw new IllegalArgumentException("Hãy điền db.username/db.password trong file cấu hình riêng.");
            return db;
        }
        private static String decode(String text){try{return URLDecoder.decode(text,StandardCharsets.UTF_8);}catch(IllegalArgumentException e){throw new IllegalArgumentException("URL encoding không hợp lệ; mật khẩu phải nằm trong db.password.");}}
        Connection connect()throws SQLException{return DriverManager.getConnection(baseUrl,properties);}
        boolean loopback(){return Set.of("127.0.0.1","localhost","[::1]","::1").contains(host);}
        List<String> cli(){return List.of("--host="+host,"--port="+port,"--username="+user,"--dbname="+name,"--no-password");}
    }
    static void target(Db db,boolean local){
        if(local){
            if(!db.loopback()||db.port!=55432||!db.name.equals("chatme_supabase_transfer_test"))throw new IllegalArgumentException("Local verification chỉ dùng DB chatme_supabase_transfer_test tại loopback:55432.");
        }else{
            if(!(db.host.endsWith(".pooler.supabase.com")||db.host.endsWith(".supabase.co"))||db.port!=5432||!db.name.equals("postgres"))throw new IllegalArgumentException("Đích phải là Supabase Direct/Session pooler cổng 5432, database postgres.");
            if(!"verify-full".equals(db.properties.getProperty("sslmode")))throw new IllegalArgumentException("Supabase yêu cầu sslmode=verify-full.");
            if(!Files.isRegularFile(Path.of(db.properties.getProperty("sslrootcert",""))))throw new IllegalArgumentException("Thiếu CA certificate trong sslrootcert.");
        }
    }
    private static void exportDatabase(Options o,Db db)throws Exception{
        if(!db.loopback()||(!db.name.equals("chat_system_db")&&!(o.localVerification&&db.name.equals("chatme_phase1_test"))))throw new IllegalArgumentException("Chỉ xuất DB ứng dụng cục bộ; test phải bật local verification.");
        if(Files.exists(o.bundle))throw new IllegalArgumentException("Bundle đã tồn tại; chọn thư mục mới để giữ bản sao lưu cũ.");
        Files.createDirectories(o.bundle);
        try(var c=db.connect()){
            c.setAutoCommit(false);c.setReadOnly(true);c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            execute(c,"SET LOCAL timezone='UTC'");
            String snapshot=scalar(c,"SELECT pg_export_snapshot()");
            Manifest data=inspect(c,"");
            command(o,db,"pg_dump",List.of("--format=custom","--schema=public","--no-owner","--no-privileges","--snapshot="+snapshot,"--file="+o.bundle.resolve("database.dump")),"export.log");
            Manifest result=new Manifest(1,Instant.now().toString(),data.postgresMajor,hash(o.bundle.resolve("database.dump")),data.tables,data.sequences);
            Files.writeString(o.bundle.resolve("manifest.json"),JSON.toJson(result)+"\n",StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
            c.rollback();System.out.println("PASS: xuất snapshot nhất quán "+result.tables.size()+" bảng vào "+o.bundle);
        }
    }
    private static void importDatabase(Options o,Db db)throws Exception{
        target(db,o.localVerification);Manifest expected=manifest(o);
        try(var c=db.connect()){
            if(!Boolean.parseBoolean(scalar(c,"SELECT pg_try_advisory_lock(740682901)::text")))throw new IllegalStateException("Một lượt chuyển DB khác đang chạy.");
            if(!tableNames(c).isEmpty())throw new IllegalStateException("Schema public của đích đã có bảng; dừng để giữ dữ liệu hiện hữu.");
            int major=Integer.parseInt(scalar(c,"SHOW server_version_num"))/10000;
            if(major<expected.postgresMajor)throw new IllegalStateException("PostgreSQL đích cũ hơn nguồn; cần kiểm tra tương thích trước.");
            command(o,db,"pg_restore",List.of("--list",o.bundle.resolve("database.dump").toString()),"toc.list");
            var list=Files.readAllLines(o.bundle.resolve("toc.list"),StandardCharsets.UTF_8).stream()
                    .filter(line->!line.matches("\\d+; \\d+ \\d+ SCHEMA - public .*"))
                    .filter(line->!line.matches("\\d+; \\d+ \\d+ EXTENSION - .*"))
                    .toList();
            Files.write(o.bundle.resolve("restore.list"),list,StandardCharsets.UTF_8);
            command(o,db,"pg_restore",List.of("--no-owner","--no-privileges","--no-comments","--no-tablespaces","--no-publications","--no-subscriptions","--use-list="+o.bundle.resolve("restore.list"),"--file="+o.bundle.resolve("restore.sql"),o.bundle.resolve("database.dump").toString()),"prepare.log");
            Files.writeString(o.bundle.resolve("prepare.sql"),"CREATE SCHEMA IF NOT EXISTS extensions;\nCREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;\n",StandardCharsets.UTF_8);
            Files.writeString(o.bundle.resolve("lockdown.sql"),lockdown(expected),StandardCharsets.UTF_8);
            // RLS/revokes commit cùng schema + dữ liệu: không có cửa sổ lộ bảng qua Data API.
            command(o,db,"psql",List.of("--no-psqlrc","--set=ON_ERROR_STOP=1","--single-transaction","--file="+o.bundle.resolve("prepare.sql"),"--file="+o.bundle.resolve("restore.sql"),"--file="+o.bundle.resolve("lockdown.sql")),"import.log");
        }
        verify(db,expected);System.out.println("PASS: khôi phục và xác minh "+expected.tables.size()+" bảng; RLS đã bật.");
    }
    private static String lockdown(Manifest m){
        StringBuilder sql=new StringBuilder();
        for(String table:m.tables.keySet())sql.append("ALTER TABLE public.").append(id(table)).append(" ENABLE ROW LEVEL SECURITY;\n");
        for(String role:List.of("anon","authenticated")){
            sql.append("DO $lockdown$ BEGIN IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname='").append(role).append("') THEN\n");
            for(String table:m.tables.keySet())sql.append("REVOKE ALL ON TABLE public.").append(id(table)).append(" FROM ").append(role).append(";\n");
            for(String sequence:m.sequences.keySet())sql.append("REVOKE ALL ON SEQUENCE public.").append(id(sequence)).append(" FROM ").append(role).append(";\n");
            sql.append("END IF; END $lockdown$;\n");
        }
        return sql.toString();
    }
    private static Manifest manifest(Options o)throws Exception{
        Manifest m=JSON.fromJson(Files.readString(o.bundle.resolve("manifest.json"),StandardCharsets.UTF_8),Manifest.class);
        if(m==null||m.format!=1||m.tables==null||m.tables.isEmpty()||m.sequences==null||!hash(o.bundle.resolve("database.dump")).equals(m.archiveSha256))throw new IllegalStateException("Bundle thiếu dữ liệu hoặc checksum archive không khớp.");
        return m;
    }
    private static void verify(Db db,Manifest expected)throws Exception{
        try(var c=db.connect()){
            c.setAutoCommit(false);c.setReadOnly(true);c.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);execute(c,"SET LOCAL timezone='UTC'");
            Manifest actual=inspect(c,expected.archiveSha256);
            if(!expected.tables.equals(actual.tables)||!expected.sequences.equals(actual.sequences))throw new IllegalStateException("Dữ liệu/sequence đích chưa khớp snapshot; chưa chuyển cấu hình ứng dụng.");
            try(var s=c.createStatement();var r=s.executeQuery("SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','p') AND NOT c.relrowsecurity")){
                r.next();if(r.getLong(1)!=0)throw new IllegalStateException("Còn bảng chưa bật RLS; chưa chuyển cấu hình ứng dụng.");
            }
            c.rollback();
        }
    }
    private static Manifest inspect(Connection c,String archiveHash)throws Exception{
        Map<String,Table> tables=new TreeMap<>();Map<String,Sequence> sequences=new TreeMap<>();
        for(String table:tableNames(c)){
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long rows=0;
            Map<Short,String> keys=new TreeMap<>();
            try(var r=c.getMetaData().getPrimaryKeys(null,"public",table)){while(r.next())keys.put(r.getShort("KEY_SEQ"),id(r.getString("COLUMN_NAME")));}
            String order=keys.isEmpty()?"to_jsonb(t)::text COLLATE \"C\"":String.join(",",keys.values());
            try(var s=c.createStatement()){s.setFetchSize(200);try(var r=s.executeQuery("SELECT to_jsonb(t)::text FROM public."+id(table)+" t ORDER BY "+order)){
                while(r.next()){digest.update(r.getString(1).getBytes(StandardCharsets.UTF_8));digest.update((byte)'\n');rows++;}
            }}
            tables.put(table,new Table(rows,HexFormat.of().formatHex(digest.digest())));
        }
        List<String> names=new ArrayList<>();
        try(var s=c.createStatement();var r=s.executeQuery("SELECT sequencename FROM pg_sequences WHERE schemaname='public' ORDER BY sequencename")){while(r.next())names.add(r.getString(1));}
        for(String name:names)try(var s=c.createStatement();var r=s.executeQuery("SELECT last_value,is_called FROM public."+id(name))){r.next();sequences.put(name,new Sequence(r.getLong(1),r.getBoolean(2)));}
        return new Manifest(1,Instant.now().toString(),Integer.parseInt(scalar(c,"SHOW server_version_num"))/10000,archiveHash,tables,sequences);
    }
    private static List<String> tableNames(Connection c)throws SQLException{
        List<String> names=new ArrayList<>();try(var s=c.createStatement();var r=s.executeQuery("SELECT table_name FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE' ORDER BY table_name")){while(r.next())names.add(r.getString(1));}return names;
    }
    private static String scalar(Connection c,String sql)throws SQLException{try(var s=c.createStatement();var r=s.executeQuery(sql)){r.next();return r.getString(1);}}
    private static void execute(Connection c,String sql)throws SQLException{try(var s=c.createStatement()){s.execute(sql);}}
    private static String id(String identifier){return '"'+identifier.replace("\"","\"\"")+'"';}
    private static String hash(Path file)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");try(var in=new DigestInputStream(Files.newInputStream(file),digest)){in.transferTo(OutputStream.nullOutputStream());}return HexFormat.of().formatHex(digest.digest());
    }
    private static void command(Options o,Db db,String tool,List<String> arguments,String log)throws Exception{
        String executable=tool+(System.getProperty("os.name").startsWith("Windows")?".exe":"");
        List<String> command=new ArrayList<>();command.add(o.pgBin.resolve(executable).toString());
        if(!tool.equals("pg_restore"))command.addAll(db.cli());command.addAll(arguments);
        Path logPath=o.bundle.resolve(log);
        ProcessBuilder builder=new ProcessBuilder(command).directory(o.root.toFile()).redirectErrorStream(true).redirectOutput(logPath.toFile());
        var env=builder.environment();
        // Do not inherit service/SSL settings which could redirect this transfer elsewhere.
        for(String key:new ArrayList<>(env.keySet()))if(key.startsWith("PG"))env.remove(key);
        env.put("PGPASSWORD",db.password);env.put("PGCONNECT_TIMEOUT","10");env.put("PGCLIENTENCODING","UTF8");
        env.put("PGSSLMODE",db.properties.getProperty("sslmode","prefer"));
        if(db.properties.containsKey("sslrootcert"))env.put("PGSSLROOTCERT",db.properties.getProperty("sslrootcert"));
        Process process=builder.start();
        if(!process.waitFor(120,TimeUnit.SECONDS)){process.destroyForcibly();process.waitFor(5,TimeUnit.SECONDS);throw new IOException(tool+" quá thời gian; xem log riêng trong bundle.");}
        if(process.exitValue()!=0)throw new IOException(tool+" thất bại; xem log riêng: "+logPath);
    }
}
