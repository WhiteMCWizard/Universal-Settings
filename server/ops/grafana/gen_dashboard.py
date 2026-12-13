# Generates dashboards/universalsettings.json. Edit this, then run:
#   python3 ops/grafana/gen_dashboard.py ops/grafana/dashboards/universalsettings.json

import json, sys

VM = {"type": "prometheus", "uid": "victoriametrics"}
VL = {"type": "victoriametrics-logs-datasource", "uid": "victorialogs"}
APP = '{service="universalsettings"}'
REQ = APP + ' route:*'

panels = []
y = 0
pid = 0

def nid():
    global pid
    pid += 1
    return pid

def row(title):
    global y
    panels.append({"type": "row", "title": title, "id": nid(), "collapsed": False,
                   "gridPos": {"x": 0, "y": y, "w": 24, "h": 1}, "panels": []})
    y += 1

def vm(expr, legend="", instant=False):
    # pies want one value per series, not every sample in the range
    return {"datasource": VM, "expr": expr, "legendFormat": legend, "refId": "A", "instant": instant, "range": not instant}

def vl(expr, qtype, legend=""):
    t = {"datasource": VL, "expr": expr, "queryType": qtype, "editorMode": "code", "refId": "A"}
    if legend:
        t["legendFormat"] = legend
    return t

def panel(kind, title, targets, x, w, h, desc="", **extra):
    p = {"type": kind, "title": title, "id": nid(), "description": desc,
         "datasource": targets[0]["datasource"],
         "gridPos": {"x": x, "y": y, "w": w, "h": h}, "targets": targets}
    for i, t in enumerate(targets):
        t["refId"] = chr(ord("A") + i)
    p.update(extra)
    panels.append(p)
    return p

def stat(title, target, x, w=4, desc="", unit="short", color="blue"):
    return panel("stat", title, [target], x, w, 4, desc,
                 options={"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False},
                          "colorMode": "value", "graphMode": "area", "textMode": "value"},
                 fieldConfig={"defaults": {"unit": unit, "color": {"mode": "fixed", "fixedColor": color}}, "overrides": []})

def ts(title, targets, x, w, h=8, desc="", unit="short", stack=False):
    return panel("timeseries", title, targets, x, w, h, desc,
                 fieldConfig={"defaults": {"unit": unit, "custom": {
                     "drawStyle": "line", "lineWidth": 2, "fillOpacity": 15, "showPoints": "never",
                     "stacking": {"mode": "normal" if stack else "none", "group": "A"}}}, "overrides": []},
                 options={"legend": {"displayMode": "list", "placement": "bottom", "showLegend": True},
                          "tooltip": {"mode": "multi", "sort": "desc"}})

def pie(title, target, x, w, h=8, desc="", no_value=None):
    defaults = {"unit": "short"}
    if no_value:
        defaults["noValue"] = no_value
    return panel("piechart", title, [target], x, w, h, desc,
                 options={"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": True},
                          "pieType": "donut", "legend": {"displayMode": "table", "placement": "right", "showLegend": True, "values": ["value", "percent"]},
                          "tooltip": {"mode": "single"}},
                 fieldConfig={"defaults": defaults, "overrides": []})

def table(title, target, x, w, h=8, desc="", sort_by=None):
    # stats queries come back prometheus-style, one frame per (group, metric);
    # turn the metric name into a column and glue the frames into one table
    return panel("table", title, [target], x, w, h, desc,
                 options={"showHeader": True, "cellHeight": "sm",
                          "sortBy": [{"displayName": sort_by, "desc": True}] if sort_by else []},
                 fieldConfig={"defaults": {}, "overrides": []},
                 transformations=[
                     {"id": "labelsToFields", "options": {"mode": "columns", "valueLabel": "__name__"}},
                     {"id": "merge", "options": {}},
                     {"id": "organize", "options": {"excludeByName": {"Time": True}}},
                 ])

# ---- players (database numbers, from /metrics)
row("Players")
stat("Players", vm("max(universalsettings_players)"), 0, desc="Everyone who ever logged in.")
stat("Active today", vm('max(universalsettings_players_active{window="24h"})'), 4, desc="Logged in within the last 24 hours.", color="green")
stat("Active this week", vm('max(universalsettings_players_active{window="7d"})'), 8, color="green")
stat("Active this month", vm('max(universalsettings_players_active{window="30d"})'), 12, color="green")
stat("New today", vm('max(universalsettings_players_new{window="24h"})'), 16, desc="First login within the last 24 hours.", color="purple")
stat("Profiles", vm("max(universalsettings_profiles)"), 20, color="orange")
y += 4
ts("Players over time", [
    vm("max(universalsettings_players)", "total"),
    vm('max(universalsettings_players_active{window="30d"})', "active 30d"),
    vm('max(universalsettings_players_active{window="7d"})', "active 7d"),
    vm('max(universalsettings_players_active{window="24h"})', "active 24h"),
], 0, 12, desc="Total vs. still around. The gap between the lines is everyone who left.")
ts("New players per day", [vm('max(universalsettings_players_new{window="24h"})', "new (rolling 24h)")], 12, 12)
y += 8
pie("Profiles by Minecraft version", vm("max by (game_version) (universalsettings_profiles_by_game_version)", "{{game_version}}", instant=True), 0, 8,
    desc="Which version last uploaded each profile.")
pie("Server list sync mode", vm("max by (scope) (universalsettings_players_by_servers_scope)", "{{scope}}", instant=True), 8, 8)
ts("Database size", [vm("max(universalsettings_db_size_bytes)", "db")], 16, 8, unit="bytes")
y += 8

# ---- clients (from logs, needs the mod's User-Agent)
row("Clients (in selected time range)")
stat("Players seen", vl(APP + " player:* | stats count_uniq(player) players", "stats"), 0, 4,
     desc="Distinct players that made any request in the selected range.", color="green")
pie("Mod versions", vl(APP + " client:mod | stats by (mod_version) count_uniq(player) players", "stats", "{{mod_version}}"), 4, 7,
    desc="Distinct players per mod version. Only clients that send the UniversalSettings User-Agent.")
pie("Loaders", vl(APP + " loader:* | stats by (loader) count_uniq(player) players", "stats", "{{loader}}"), 11, 6,
    desc="Only clients that send the full User-Agent (the release after 0.2.0). Older ones only report their mod version.",
    no_value="Waiting for clients newer than 0.2.0")
pie("Minecraft versions", vl(APP + " mc_version:* | stats by (mc_version) count_uniq(player) players", "stats", "{{mc_version}}"), 17, 7)
y += 8

# ---- traffic (from logs)
row("Traffic")
ts("Requests", [vl(REQ + " | stats count() requests, count() if (status:>=400 status:<500 -status:404) client_errors, count() if (status:>=500) server_errors", "statsRange")],
   0, 12, desc="404s don't count as errors: a player without a default profile yet gets one on purpose.")
ts("Response time", [vl(REQ + " | stats quantile(0.5, ms) p50, quantile(0.95, ms) p95, quantile(0.99, ms) p99", "statsRange")], 12, 12, unit="ms")
y += 8
table("Routes", vl(REQ + " | stats by (route) count() requests, count() if (status:>=500) errors, quantile(0.95, ms) p95_ms, max(ms) max_ms | sort by (requests desc)", "stats"),
      0, 12, h=9, sort_by="requests")
ts("Auth failures", [vl(APP + ' event:"auth.failed" | stats by (reason) count() failures', "statsRange", "{{reason}}")], 12, 12, h=9,
   desc="not_joined: client didn't do the mojang join (offline/cracked). mojang_unavailable: mojang's session server is having a moment.",
   stack=True)
y += 9

# ---- logs
row("Logs")
panel("logs", "Warnings and errors", [vl(APP + " level:in(warn,error,fatal)", "instant")], 0, 24, 8,
      options={"showTime": True, "wrapLogMessage": True, "sortOrder": "Descending", "enableLogDetails": True})
y += 8
panel("logs", "All logs", [vl(APP, "instant")], 0, 24, 14,
      options={"showTime": True, "wrapLogMessage": False, "sortOrder": "Descending", "enableLogDetails": True})

dash = {
    "uid": "universalsettings",
    "title": "Universal Settings",
    "tags": ["universalsettings"],
    "timezone": "browser",
    "editable": True,
    "graphTooltip": 1,
    "refresh": "1m",
    "time": {"from": "now-7d", "to": "now"},
    "schemaVersion": 41,
    "version": 1,
    "panels": panels,
    "templating": {"list": []},
    "annotations": {"list": []},
}
json.dump(dash, open(sys.argv[1], "w"), indent=2)
print(len(panels), "panels")
