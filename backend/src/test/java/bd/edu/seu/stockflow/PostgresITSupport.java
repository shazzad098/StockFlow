package bd.edu.seu.stockflow;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

@SpringBootTest
@ActiveProfiles("test")
public abstract class PostgresITSupport {
    private record Database(String url, String user, String password) {}

    private interface Restart { void run() throws Exception; }
    private static Restart restart;
    private static Path cluster;
    private static Path nativeCtl;
    private static int testPort;

    protected interface RestoreCheck {
        void verify(String url,String user,String password) throws Exception;
    }

    private static void copyCluster(Path from,Path to) throws Exception {
        try(var paths=Files.walk(from)){
            for(Path source:paths.toList()){
                if(Files.isSymbolicLink(source))throw new IOException("Fixture must not contain external tablespaces");
                Files.copy(source,to.resolve(from.relativize(source)));
            }
        }
    }

    private static void startCopy(Path directory,int port) throws Exception {
        run(nativeCtl,cluster,"start","-w","-D",directory.toString(),"-l",cluster.resolve(directory.getFileName()+".log").toString(),
                "-o","-p "+port+" -h 127.0.0.1");
    }

    protected static void restoreIsolatedCluster(RestoreCheck check) throws Exception {
        if(cluster==null)throw new IllegalStateException("Native PostgreSQL fixture required");
        Path data=cluster.resolve("data");
        Path backup=cluster.resolve("backup");
        Path restored=cluster.resolve("restored");
        run(nativeCtl,cluster,"stop","-m","fast","-w","-D",data.toString());
        try{
            if(Files.exists(data.resolve("postmaster.pid")))throw new IOException("Fixture still running");
            copyCluster(data,backup);
        }finally{startCopy(data,testPort);}
        copyCluster(backup,restored);
        int port;
        try(var socket=new ServerSocket(0)){port=socket.getLocalPort();}
        startCopy(restored,port);
        try{
            check.verify("jdbc:postgresql://127.0.0.1:"+port+"/stockflow_test",DB.user(),DB.password());
        }finally{run(nativeCtl,cluster,"stop","-m","fast","-w","-D",restored.toString());}
    }
    protected static void restartIsolatedCluster() throws Exception {restart.run();}
    private static final Database DB = createDatabase();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DB::url);
        properties.add("spring.datasource.username", DB::user);
        properties.add("spring.datasource.password", DB::password);
        properties.add("spring.flyway.url", DB::url);
        properties.add("spring.flyway.user", DB::user);
        properties.add("spring.flyway.password", DB::password);
    }

    private static Database createDatabase() {
        var bin = System.getenv("STOCKFLOW_TEST_PG_BIN");
        if (bin == null || bin.isBlank()) {
            var postgres = new PostgreSQLContainer<>("postgres:17.12").withDatabaseName("stockflow_test");
            postgres.start();
            restart=()->{
                postgres.getDockerClient().restartContainerCmd(postgres.getContainerId()).exec();
                org.awaitility.Awaitility.await().atMost(60,TimeUnit.SECONDS).until(()->{
                    try(var connection=DriverManager.getConnection(postgres.getJdbcUrl(),postgres.getUsername(),postgres.getPassword())){
                        return connection.isValid(2);
                    } catch(java.sql.SQLException ex){return false;}
                });
            };
            return new Database(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        }
        try {
            return startIsolatedCluster(Path.of(bin).toAbsolutePath());
        } catch (Exception e) {
            throw new IllegalStateException("Cannot start isolated PostgreSQL", e);
        }
    }

    // Only accepts the location of executables. Never attach tests to a pre-existing cluster.
    private static Database startIsolatedCluster(Path bin) throws Exception {
        var root = Files.createTempDirectory(Path.of("target"), "pg-test-").toAbsolutePath();
        var data = root.resolve("data");
        String user = "stockflow_test";
        String password = UUID.randomUUID().toString();
        var secret = Files.writeString(root.resolve("secret"), password);
        try {
            run(bin.resolve("initdb"), root, "-D", data.toString(), "-U", user,
                    "--encoding=UTF8", "--locale=C", "--auth=scram-sha-256", "--pwfile=" + secret);
        } finally {
            Files.deleteIfExists(secret);
        }
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        var ctl = bin.resolve("pg_ctl"); cluster=root; nativeCtl=ctl; testPort=port;
        run(ctl, root, "start", "-w", "-D", data.toString(), "-l", root.resolve("server.log").toString(),
                "-o", "-p " + port + " -h 127.0.0.1");
        restart=()->run(ctl,root,"restart","-m","fast","-w","-D",data.toString(),"-l",root.resolve("server.log").toString());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                run(ctl, root, "stop", "-m", "fast", "-w", "-D", data.toString());
            } catch (Exception e) {
                System.err.println("Test cluster shutdown failed at " + root);
            }
        }));
        String base = "jdbc:postgresql://127.0.0.1:" + port + "/";
        try (var connection = DriverManager.getConnection(base + "postgres", user, password);
             var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE stockflow_test");
        }
        return new Database(base + "stockflow_test", user, password);
    }

    private static void run(Path executable, Path root, String... arguments) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add(executable.toString());
        command.addAll(java.util.List.of(arguments));
        var log = root.resolve("bootstrap.log").toFile();
        var process = new ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log)).start();
        if (!process.waitFor(180, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            throw new IOException("Timed out. See " + log);
        }
        if (process.exitValue() != 0) throw new IOException("PostgreSQL failed. See " + log);
    }
}


