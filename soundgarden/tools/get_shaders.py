"""Для проверки с шейдерами: берёт с Modrinth Iris, подходящий к нему Sodium и шейдерпак. В мод ничего из этого не входит."""
import json, os, sys, urllib.parse, urllib.request

GAME = "1.21.1"


def get(path, **q):
    q = {k: json.dumps(v) for k, v in q.items()}
    r = urllib.request.Request("https://api.modrinth.com/v2/" + path + ("?" + urllib.parse.urlencode(q) if q else ""), headers={"User-Agent": "Zanked/soundgarden-check"})
    return json.load(urllib.request.urlopen(r, timeout=60))


def save(version, folder):
    f = next((f for f in version["files"] if f["primary"]), version["files"][0])
    to = os.path.join(folder, f["filename"])
    urllib.request.urlretrieve(f["url"], to)
    print(version["version_number"], "->", to)
    return f["filename"]


def latest(project, **q):
    all_ = get(f"project/{project}/version", **q)
    return next((v for v in all_ if v["version_type"] == "release"), all_[0])


run, pack = sys.argv[1:3]
iris = latest("iris", loaders=["neoforge"], game_versions=[GAME])
save(iris, run + "/mods")
sodium = next((d for d in iris["dependencies"] if d["project_id"] == get("project/sodium")["id"]), {})
save(get("version/" + sodium["version_id"]) if sodium.get("version_id") else latest("sodium", loaders=["neoforge"], game_versions=[GAME]), run + "/mods")
try:
    v = latest(pack, game_versions=[GAME])
except IndexError:
    v = latest(pack)
name = save(v, run + "/shaderpacks")
open(run + "/config/iris.properties", "w").write(f"shaderPack={name}\nenableShaders=true\ndisableUpdateMessage=true\n")
