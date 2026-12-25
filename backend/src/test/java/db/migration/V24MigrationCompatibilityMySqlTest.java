package db.migration;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named="SMARTSTOCK_V24_MIGRATION_TESTS", matches="true")

/** Disposable MySQL verification for the release V24/V25 migration repair. */
class V24MigrationCompatibilityMySqlTest {
    private final String host = env("SMARTSTOCK_TEST_DB_HOST", "127.0.0.1");
    private final String port = env("SMARTSTOCK_TEST_DB_PORT", "3312");
    private final String user = requiredEnv("SMARTSTOCK_TEST_DB_USERNAME");
    private final String password = requiredEnv("SMARTSTOCK_TEST_DB_PASSWORD");
    private final String serverVersion = queryAdmin("SELECT VERSION()");

    @Test void freshSchemaMigratesWithUniqueTenantParentKeys() throws Exception {
        String db = createSchema("smartstock_v24_fresh");
        try {
            Flyway f = current(db); f.migrate();
            assertEquals("35", f.info().current().getVersion().getVersion());
            assertUnique(db,"sale_items","uq_sale_items_shop_id");
            assertUnique(db,"inventory_batches","uq_inventory_batches_shop_id");
            assertUnique(db,"sale_batch_allocations","uq_sale_batch_allocations_shop_id");
            assertFks(db);
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='24' AND success=1"));
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='25' AND success=1"));
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='27' AND success=1"));
        } finally { dropSchema(db); }
    }

    @Test void failedV24PartialDdlRecoversAndRepeatedRepairIsNoOp() throws Exception {
        String db=createSchema("smartstock_v24_failed"); Path legacy=legacyLocation(24);
        try {
            currentTo23(db).migrate();
            Flyway old=legacy(db,legacy);
            if (!serverVersion.startsWith("8.4.")) {
                old.migrate(); assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='24' AND success=1"));
                assertEquals(2,count(db,"SELECT COUNT(*) FROM information_schema.key_column_usage WHERE constraint_schema='"+db+"' AND table_name='sale_batch_allocations' AND constraint_name='fk_sale_batch_allocations_item'")); return;
            }
            FlywayException failure=assertThrows(FlywayException.class,old::migrate);
            assertTrue(causes(failure).contains("Missing unique key"),causes(failure));
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='24' AND success=0"));
            assertEquals(2,count(db,"SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema='"+db
                    +"' AND table_name='inventory_batches' AND index_name='ix_inventory_batches_shop_id' AND non_unique=1"));
            assertEquals(0,count(db,"SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='"+db+"' AND table_name='sale_batch_allocations'"));
            // Exercise a second partial preparatory state. The exact unique key must be retained and reused.
            execute(db,"ALTER TABLE sale_items ADD UNIQUE KEY uq_sale_items_shop_id (shop_id,id)");
            Flyway fixed=current(db); fixed.repair(); fixed.migrate(); fixed.repair(); fixed.migrate();
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='24' AND success=1"));
            assertEquals(0,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='24' AND success=0"));
            assertEquals(2,count(db,"SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema='"+db
                    +"' AND table_name='inventory_batches' AND index_name='ix_inventory_batches_shop_id'"));
            assertFks(db);
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='27' AND success=1"));
        } finally { dropSchema(db); deleteTree(legacy); }
    }

    @Test void successfulLegacyV24V25ChecksumsRepairAndAllocationsSurviveUpgrade() throws Exception {
        Path legacy=legacyLocation(26); boolean is84=serverVersion.startsWith("8.4.");
        boolean transfer=!is84 && Boolean.parseBoolean(env("SMARTSTOCK_PREPARE_LEGACY_TRANSFER","false"));
        String db=is84 ? env("SMARTSTOCK_LEGACY_V24_SCHEMA","smartstock_v24_legacy_transfer")
                : transfer ? env("SMARTSTOCK_LEGACY_V24_SCHEMA","smartstock_v24_legacy_transfer") : createSchema("smartstock_v24_legacy");
        if(is84) assertTrue(schemaExists(db),"Import the successful MySQL 8.0.46 V26 fixture before this test");
        if(transfer) assertFalse(schemaExists(db),"Refusing to overwrite transfer schema "+db);
        if(transfer) { if(!db.matches("smartstock_v24_[A-Za-z0-9_]+")) throw new IllegalArgumentException("Unsafe transfer schema "+db);
            executeAdmin("CREATE DATABASE `"+db+"` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"); }
        try {
            if(!is84) { legacy(db,legacy).migrate(); seedAllocation(db); }
            if(transfer) { assertEquals(1,allocationCount(db)); assertEquals(1,allocationIntegrity(db)); return; }
            long old24=checksum(db,"24"),old25=checksum(db,"25");
            assertEquals(1,allocationCount(db)); assertEquals(1,allocationIntegrity(db));
            Flyway fixed=current(db);
            assertThrows(FlywayException.class,fixed::validate,"old V24/V25 checksums must be reconciled explicitly");
            fixed.repair(); fixed.migrate();
            assertNotEquals(old24,resolvedChecksum(fixed,"24")); assertNotEquals(old25,resolvedChecksum(fixed,"25"));
            assertEquals(resolvedChecksum(fixed,"24"),checksum(db,"24"));
            assertEquals(resolvedChecksum(fixed,"25"),checksum(db,"25"));
            assertEquals(1,count(db,"SELECT COUNT(*) FROM flyway_schema_history WHERE version='27' AND success=1"));
            assertEquals(1,allocationCount(db)); assertEquals(1,allocationIntegrity(db));
            assertFks(db); assertCrossShopRejected(db);
            fixed.repair(); fixed.migrate();
            assertEquals(1,allocationCount(db)); assertEquals(1,allocationIntegrity(db));
        } finally { if(!transfer) dropSchema(db); deleteTree(legacy); }
    }

    private Path legacyLocation(int through) throws IOException {
        Path dir=Files.createTempDirectory("smartstock-old-v24-");
        try(var files=Files.list(Path.of("src/main/resources/db/migration"))) {
            files.filter(p->p.getFileName().toString().matches("V\\d+__.*\\.sql"))
                    .filter(p->version(p)<24).forEach(p->copy(p,dir.resolve(p.getFileName())));
        }
        for(int v=24;v<=through;v++) {
            String d=switch(v){case 24->"record_sale_batch_allocations";case 25->"add_sales_returns_and_refunds";case 26->"purchase_line_lot_suggestions";default->throw new IllegalArgumentException();};
            Path f=Path.of("src/test/resources/legacy-migrations/V"+v+"__"+d+".sql");
            Files.copy(f,dir.resolve(f.getFileName()));
        }
        return dir;
    }
    private static int version(Path p){var m=java.util.regex.Pattern.compile("V(\\d+)__.*\\.sql").matcher(p.getFileName().toString());return m.matches()?Integer.parseInt(m.group(1)):999;}
    private static void copy(Path a,Path b){try{Files.copy(a,b);}catch(IOException e){throw new java.io.UncheckedIOException(e);}}
    private Flyway legacy(String db,Path dir){return Flyway.configure().dataSource(url(db),user,password).locations("filesystem:"+dir.toAbsolutePath()).load();}
    private Flyway current(String db){return Flyway.configure().dataSource(url(db),user,password).locations("classpath:db/migration").load();}
    private Flyway currentTo23(String db){return Flyway.configure().dataSource(url(db),user,password).locations("classpath:db/migration").target("23").load();}

    private void seedAllocation(String db)throws SQLException{
        execute(db,"INSERT INTO shops(id,name,location) VALUES(1,'Migration shop','Test locality'),(2,'Other shop','Elsewhere')");
        execute(db,"INSERT INTO products(id,shop_id,name,unit,selling_price) VALUES(1,1,'Rice','kg',30)");
        execute(db,"INSERT INTO sales(id,shop_id,sold_at,total_amount,subtotal) VALUES(1,1,'2026-01-01 00:00:00',60,60)");
        execute(db,"INSERT INTO sale_items(id,shop_id,sale_id,product_id,line_number,quantity,unit,unit_price,line_total,unit_cost_at_sale) VALUES(1,1,1,1,1,2,'kg',30,60,12)");
        execute(db,"INSERT INTO inventory_batches(id,shop_id,product_id,batch_number,expiry_date,quantity,unit_cost) VALUES(1,1,1,'OLD-LOT','2027-01-01',8,12)");
        execute(db,"INSERT INTO sale_batch_allocations(shop_id,sale_item_id,inventory_batch_id,quantity,unit_cost,allocation_type) VALUES(1,1,1,2,12,'FEFO')");
    }
    private void assertFks(String db)throws SQLException{
        fk(db,"sale_batch_allocations","fk_sale_batch_allocations_item","sale_items","shop_id,id","shop_id,sale_item_id");
        fk(db,"sale_batch_allocations","fk_sale_batch_allocations_batch","inventory_batches","shop_id,id","shop_id,inventory_batch_id");
        fk(db,"sale_return_items","fk_sale_return_items_sale_line","sale_items","shop_id,id","shop_id,sale_item_id");
        fk(db,"sale_return_allocations","fk_sale_return_allocations_batch","inventory_batches","shop_id,id","shop_id,inventory_batch_id");
        fk(db,"sale_return_allocations","fk_sale_return_allocations_source","sale_batch_allocations","shop_id,id","shop_id,source_sale_batch_allocation_id");
    }
    private void fk(String db,String table,String name,String parent,String parentCols,String childCols)throws SQLException{
        String sql="SELECT CONCAT(REFERENCED_TABLE_NAME,'|',GROUP_CONCAT(REFERENCED_COLUMN_NAME ORDER BY ORDINAL_POSITION),'|',GROUP_CONCAT(COLUMN_NAME ORDER BY ORDINAL_POSITION)) FROM information_schema.key_column_usage WHERE constraint_schema='"+db+"' AND table_name='"+table+"' AND constraint_name='"+name+"' GROUP BY REFERENCED_TABLE_NAME";
        assertEquals(parent+"|"+parentCols+"|"+childCols,query(db,sql),table+"."+name);
    }
    private void assertUnique(String db,String table,String name)throws SQLException{
        String actual=query(db,"SELECT GROUP_CONCAT(column_name ORDER BY seq_in_index) FROM information_schema.statistics WHERE table_schema='"+db+"' AND table_name='"+table+"' AND index_name='"+name+"' AND non_unique=0");
        assertEquals("shop_id,id",actual,table+"."+name);
    }
    private void assertCrossShopRejected(String db){assertThrows(SQLException.class,()->execute(db,"INSERT INTO sale_batch_allocations(shop_id,sale_item_id,inventory_batch_id,quantity,allocation_type) VALUES(2,1,1,1,'CROSS_SHOP')"));}
    private long allocationCount(String db)throws SQLException{return count(db,"SELECT COUNT(*) FROM sale_batch_allocations");}
    private long allocationIntegrity(String db)throws SQLException{return count(db,"SELECT COUNT(*) FROM sale_batch_allocations a JOIN sale_items s ON s.shop_id=a.shop_id AND s.id=a.sale_item_id JOIN inventory_batches b ON b.shop_id=a.shop_id AND b.id=a.inventory_batch_id WHERE a.quantity=2 AND a.unit_cost=12 AND s.unit_cost_at_sale=12");}
    private long checksum(String db,String version)throws SQLException{return Long.parseLong(query(db,"SELECT checksum FROM flyway_schema_history WHERE version='"+version+"' AND success=1"));}
    private long resolvedChecksum(Flyway f,String v){return Arrays.stream(f.info().all()).filter(i->i.getVersion()!=null&&i.getVersion().getVersion().equals(v)).findFirst().orElseThrow().getResolvedChecksum();}

    private String createSchema(String prefix)throws SQLException{String db=prefix+"_"+UUID.randomUUID().toString().replace("-","").substring(0,10);executeAdmin("CREATE DATABASE `"+db+"` CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");return db;}
    private boolean schemaExists(String db)throws SQLException{return Long.parseLong(queryAdmin("SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='"+db+"'"))==1;}
    private void dropSchema(String db)throws SQLException{if(!db.matches("smartstock_v24_[A-Za-z0-9_]+"))throw new IllegalArgumentException("Refusing to drop non-test schema "+db);executeAdmin("DROP DATABASE `"+db+"`");}
    private void execute(String db,String sql)throws SQLException{try(Connection c=DriverManager.getConnection(url(db),user,password);Statement s=c.createStatement()){s.execute(sql);}}
    private void executeAdmin(String sql)throws SQLException{try(Connection c=DriverManager.getConnection(serverUrl(),user,password);Statement s=c.createStatement()){s.execute(sql);}}
    private long count(String db,String sql)throws SQLException{return Long.parseLong(query(db,sql));}
    private String query(String db,String sql)throws SQLException{try(Connection c=DriverManager.getConnection(url(db),user,password);Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){r.next();return r.getString(1);}}
    private String queryAdmin(String sql){try(Connection c=DriverManager.getConnection(serverUrl(),user,password);Statement s=c.createStatement();ResultSet r=s.executeQuery(sql)){r.next();return r.getString(1);}catch(SQLException e){throw new IllegalStateException("Disposable MySQL is unavailable",e);}}
    private String serverUrl(){return "jdbc:mysql://"+host+":"+port+"/?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";}
    private String url(String db){return "jdbc:mysql://"+host+":"+port+"/"+db+"?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC";}
    private static String env(String k,String d){return System.getenv().getOrDefault(k,d);}
    private static String requiredEnv(String k){String x=System.getenv(k);if(x==null||x.isBlank())throw new IllegalStateException("Set "+k+" for disposable MySQL tests");return x;}
    private static String causes(Throwable e){StringBuilder b=new StringBuilder();for(Throwable x=e;x!=null;x=x.getCause())b.append(x).append('\n');return b.toString();}
    private static void deleteTree(Path root)throws IOException{if(root!=null&&Files.exists(root))try(var p=Files.walk(root)){for(Path x:p.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(x);}}
}
