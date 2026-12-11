#!/usr/bin/env -S python3 -I
"""Prints the rows of a read-only SQL query on a journey's library.db: sql.py <build/verify/run> "SELECT ..." """
import sqlite3, sys
if len(sys.argv) != 3:
    sys.exit("usage: sql.py <run-dir or library.db> <SELECT ...>")
path = sys.argv[1] if sys.argv[1].endswith(".db") else sys.argv[1].rstrip("/") + "/library.db"
con = sqlite3.connect(f"file:{path}?mode=ro", uri=True)
cur = con.execute(sys.argv[2])
print("\t".join(d[0] for d in cur.description or []))
for row in cur:
    print("\t".join("" if v is None else str(v) for v in row))
