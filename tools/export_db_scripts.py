#!/usr/bin/env python3
"""Export the seeded H2 database into schema.sql and seed.sql.

The runtime schema is created by Hibernate (ddl-auto) and seeded programmatically by
GoldenDataSeeder/GoldenFixtures. This tool snapshots a *running, seeded* instance using
the H2 SCRIPT command and splits the dump into:

    backend/src/main/resources/db/schema.sql   DDL: tables, constraints, indexes
    backend/src/main/resources/db/seed.sql     INSERT statements for the golden fixtures

Usage (engine running on a temporary file-backed H2 database):

    python3 tools/export_db_scripts.py \
        --jdbc-url 'jdbc:h2:file:/tmp/obs-export/obs;AUTO_SERVER=TRUE'

The temporary instance can be started with:

    java -jar backend/target/interest-engine-1.0.0.jar --server.port=8094 \
      --spring.datasource.url='jdbc:h2:file:/tmp/obs-export/obs;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1' \
      --spring.jpa.hibernate.ddl-auto=create-drop --obs.seed.enabled=true
"""
from __future__ import annotations

import argparse
import collections
import re
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_OUT_DIR = ROOT / "backend" / "src" / "main" / "resources" / "db"
DEFAULT_JAVA = Path("/opt/homebrew/opt/openjdk/bin/java")


def find_h2_jar() -> Path:
    repo = Path.home() / ".m2" / "repository" / "com" / "h2database" / "h2"
    hits = sorted(repo.glob("*/*.jar"))
    if not hits:
        raise SystemExit(f"No H2 jar found under {repo}")
    return hits[-1]


def parse_statements(raw_sql: str) -> list[str]:
    """Turn an H2 SCRIPT dump into individual statements.

    H2 writes one statement per entry; continuation lines (CREATE TABLE columns,
    multi-row VALUES) end with ',' and only the closing line ends with ';'.
    """
    statements: list[str] = []
    buf: list[str] = []
    for line in raw_sql.splitlines():
        s = line.rstrip()
        if not s or s.startswith("--") or s == ";":
            continue
        if s.startswith("SET ") or s.startswith("CREATE USER"):
            continue
        buf.append(s)
        if s.endswith(";"):
            statements.append("\n".join(buf))
            buf = []
    if buf:
        raise SystemExit("Unterminated SQL statement in H2 dump: " + " ".join(buf)[:120])
    return statements


def split_statements(statements: list[str]) -> tuple[list[str], list[str]]:
    schema, seed = [], []
    for st in statements:
        if st.startswith("INSERT INTO"):
            seed.append(st)
        elif st.startswith(("CREATE ", "ALTER ")):
            schema.append(st)
        else:
            raise SystemExit("Unexpected statement in H2 dump: " + st[:80])
    return schema, seed


def count_rows(seed_statements: list[str]) -> dict[str, int]:
    """Count value tuples per INSERT INTO block (each tuple = one row)."""
    rows: dict[str, int] = collections.Counter()
    for st in seed_statements:
        table = re.match(r'INSERT INTO "PUBLIC"\."([A-Z0-9_]+)"', st).group(1)
        body = st.split("VALUES", 1)[1]
        # Each row starts with "(" at the beginning of a line; continuation lines
        # have no leading "(", so count "(" at line starts.
        rows[table] += sum(1 for line in body.splitlines() if line.startswith("("))
    return dict(sorted(rows.items()))


def main() -> None:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--jdbc-url", default="jdbc:h2:file:/tmp/obs-export/obs;AUTO_SERVER=TRUE")
    ap.add_argument("--user", default="sa")
    ap.add_argument("--password", default="")
    ap.add_argument("--out-dir", type=Path, default=DEFAULT_OUT_DIR)
    ap.add_argument("--h2-jar", type=Path)
    ap.add_argument("--java", type=Path, default=DEFAULT_JAVA)
    args = ap.parse_args()

    h2_jar = args.h2_jar or find_h2_jar()
    java = args.java if args.java.exists() else Path("java")

    with tempfile.TemporaryDirectory() as tmp:
        dump = Path(tmp) / "full_raw.sql"
        sql = f"SCRIPT TO '{dump}'"
        cmd = [
            str(java), "-cp", str(h2_jar), "org.h2.tools.Shell",
            "-url", args.jdbc_url, "-user", args.user, "-password", args.password,
            "-sql", sql,
        ]
        subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL)
        raw = dump.read_text(encoding="utf-8")

    statements = parse_statements(raw)
    schema, seed = split_statements(statements)
    counts = count_rows(seed)

    out_dir: Path = args.out_dir
    out_dir.mkdir(parents=True, exist_ok=True)

    schema_header = (
        "-- OBS Credit Interest Engine — H2 schema (exported from the seeded JPA model)\n"
        "-- Source of truth at runtime: Hibernate ddl-auto + GoldenDataSeeder/GoldenFixtures.\n"
        "-- This snapshot is for review, external tooling and test verification.\n"
        "-- Regenerate with: python3 tools/export_db_scripts.py\n"
        "-- Tables: " + ", ".join(sorted({re.match(r'CREATE CACHED TABLE "PUBLIC"\."([A-Z0-9_]+)"', s).group(1)
                                             for s in schema if s.startswith("CREATE CACHED TABLE")})) + "\n\n"
    )
    schema_sql = schema_header + "\n\n".join(schema) + "\n"

    seed_header = (
        "-- OBS Credit Interest Engine — golden fixture seed data\n"
        "-- Exported from a freshly seeded instance (random ids/timestamps are snapshot values).\n"
        "-- Rows per table: " + ", ".join(f"{t}={n}" for t, n in counts.items()) + "\n"
        "-- Load after schema.sql (see db/README.md). Regenerate with: python3 tools/export_db_scripts.py\n\n"
    )
    seed_sql = seed_header + "\n\n".join(seed) + "\n"

    (out_dir / "schema.sql").write_text(schema_sql, encoding="utf-8")
    (out_dir / "seed.sql").write_text(seed_sql, encoding="utf-8")
    print(f"wrote {out_dir / 'schema.sql'} ({len(schema)} statements)")
    print(f"wrote {out_dir / 'seed.sql'} ({len(seed)} inserts; rows: {counts})")


if __name__ == "__main__":
    main()
