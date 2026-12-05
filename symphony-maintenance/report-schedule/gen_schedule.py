"""Generate Symphony report-scheduler entries for the daily maintenance reports.
Writes .set/.selans files and the new schedlist lines into ./daily_out (CRLF), nothing on the server."""
import os, sys

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "daily_out")
os.makedirs(OUT, exist_ok=True)

TAIL = "0|3||0|Library notice|ENGLISH|"
STD = ["operator|0||ADMIN|", "station|0||PCGUI-DISP|", "mode|0||RPT_GUI|"]

# id, report, label, next run (YYYYMMDDHHMM), desc value, title value, copyright line, selans header
REPORTS = [
    ("aaay", "aduusertext", "$<add_delete_update_user>", "202612052330",
     "Run adds, deletes and updates to user databases.", "aduusertext",
     "# Copyright (c) 1992 - 2000, Sirsi Corporation.", "ADUUSERTEXT REPORT"),
    ("aaaz", "setdelinq", "$<update_user_delinq_status>", "202612060030",
     "$(14783)", "$(14782)", "# Copyright (c) 1982 - 2001, Sirsi Corporation.", "SETDELINQ REPORT"),
    ("aaba", "consolidate", "$<consolidate_daily_logs>", "202612060045",
     "$(14595)", "$(14594)", "# Copyright (c) 1992 - 2000, Sirsi Corporation.", "CONSOLIDATE REPORT"),
    ("aabb", "statlog", "$<statistics_log>", "202612060115",
     "$(14797)", "$(14796)", "# Copyright (c) 1992 - 2000, Sirsi Corporation.", "STATLOG REPORT"),
    ("aabc", "syncpolicy", "$<sync_policies>", "202612060130",
     "$(14870)", "$(14869)", "# Copyright (c) 1982 - 2009, SirsiDynix.", "SYNCPOLICY REPORT"),
]
# frequency per id: d1 daily; wN weekly (1=Sun..7=Sat, 6=Fri); mN monthly on day N. Default d1.
FREQ = {}
# extra option lines (.set) and selans section, per id
OPTS = {}

C2005 = "# Copyright (c) 1992 - 2005, Sirsi Corporation."
C2000 = "# Copyright (c) 1992 - 2000, Sirsi Corporation."
REORG_SEL = lambda v: ["REORGTEXT REPORT\t\tReorg Selection Criteria", "", f"  * Reorgtext Selection : {v} ", "", "-" * 77, ""]
REPORTS += [
    ("aabd", "reorgtext", "$<reorganize_text_dictionary>", "202612110230",
     "$(14765)", "$(14764)", C2005, "REORGTEXT REPORT"),
    ("aabe", "reorgusertext", "$<reorganize_user_dictionary>", "202612110300",
     "$(18154)", "reorgusertext", C2000, "REORGUSERTEXT REPORT"),
    ("aabf", "prepstand", "$<prepare_standalone>", "202612110330",
     "$(14871)", "prepstand", C2000, "PREPSTAND REPORT"),
    ("aabg", "analyze", "$<analyze_oracle_tables>", "202612110400",
     "$(14507)", "$(14506)", C2000, "ANALYZE REPORT"),
    ("aabh", "reorgtext", "$<reorganize_text_dictionary>", "202701010500",
     "$(14765)", "$(14764)", C2005, "REORGTEXT REPORT"),
]
FREQ.update({"aabd": "w6", "aabe": "w6", "aabf": "w6", "aabg": "w6", "aabh": "m1"})
OPTS["aabd"] = (["reorg|0||INDEX|"], REORG_SEL("INDEX"))
OPTS["aabh"] = (["reorg|0||TEXT|"], REORG_SEL("TEXT"))

def w(name, lines):
    with open(os.path.join(OUT, name), "wb") as f:
        f.write(("\r\n".join(lines) + "\r\n").encode("utf-8"))

sched_lines = []
for rid, rpt, label, nxt, desc, title, copy, hdr in REPORTS:
    setopts, selsec = OPTS.get(rid, ([], []))
    w(rid + ".set", [copy, "", f"desc|0||{desc}|", f"title|0||-t{title}|", "footer|0|||"] + setopts + STD)
    w(rid + ".selans", [f"{hdr}\t\tBasic Information", "", "This report is set up to produce:", f"  {desc}", "",
                        "The finished report will be titled as follows:", f"  * Title : {title}", "  * Footer : ", "",
                        "-" * 77, ""] + selsec)
    sched_lines.append(f"{rid}|{rpt}|{label}|{FREQ.get(rid, 'd1')}|{nxt}|0000000000|ADMIN||||||{TAIL}")

with open(os.path.join(OUT, "new_schedlist_lines.txt"), "w", newline="") as f:
    f.write("\r\n".join(sched_lines) + "\r\n")
print("\n".join(sched_lines))
