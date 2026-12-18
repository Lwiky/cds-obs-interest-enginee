# Database scripts

The runtime database is H2 2.2.224 and normally created/updated by Hibernate
(`spring.jpa.hibernate.ddl-auto`) and populated by `GoldenDataSeeder` /
`GoldenFixtures` in Java. The two SQL files here are a reproducible snapshot of
that state:

| File | Contents |
|---|---|
| `schema.sql` | DDL for the 9 JPA tables: columns, primary keys, unique constraints and indexes |
| `seed.sql` | `INSERT` statements for the golden fixtures (27 account profiles, 19 schemes, 36 tier cells, 7 fixings, 2 TC-024 accruals, 1 TC-024 adjustment) |

`DatabaseScriptTest` loads both files into an empty in-memory H2 database and
asserts the row counts and spot-check fixtures (AUD scheme day option `B`,
ACC-008 default scheme, ACC-TC024 ledger rows).

## Loading into a fresh H2 database

```sql
RUNSCRIPT FROM 'backend/src/main/resources/db/schema.sql';
RUNSCRIPT FROM 'backend/src/main/resources/db/seed.sql';
```

The app itself does **not** execute these files: Hibernate `ddl-auto` plus the
Java seeder remain the source of truth at runtime. The SQL files never override
the app's configuration.

## Regenerating the SQL files

1. Start the engine against a temporary, seeded file database (not the normal
   `./data/obs` database):

   ```bash
   rm -rf /tmp/obs-export && mkdir -p /tmp/obs-export
   cd backend
   JAVA_HOME=/opt/homebrew/opt/openjdk java -jar target/interest-engine-1.0.0.jar \
     --server.port=8094 \
     --spring.datasource.url='jdbc:h2:file:/tmp/obs-export/obs;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1' \
     --spring.jpa.hibernate.ddl-auto=create-drop \
     --obs.seed.enabled=true
   ```

2. Export the schema and rows with the H2 `SCRIPT` command (uses the H2 jar in
   `~/.m2/repository/com/h2database/h2/2.2.224/`):

   ```bash
   python3 tools/export_db_scripts.py \
     --jdbc-url 'jdbc:h2:file:/tmp/obs-export/obs;AUTO_SERVER=TRUE'
   ```

   The exporter strips H2 settings/user statements, splits DDL into
   `schema.sql` and rows into `seed.sql`, and rewrites both files in place.

3. Stop the temporary engine, then run the backend tests (the SQL scripts are
   on the test classpath):

   ```bash
   cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk mvn -q test
   ```

Note: timestamps and generated ids in `seed.sql` are snapshot values from the
exporting run; they are fixed fixture data and are not read by the seeder.
