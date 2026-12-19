"""Query OSV for exact versions in a Maven dependency:tree JSON file."""
import json
import sys
import urllib.request
from pathlib import Path


def packages(node, found):
    group, artifact, version = node.get("groupId"), node.get("artifactId"), node.get("version")
    if group and artifact and version and not version.endswith("SNAPSHOT"):
        found.add((group, artifact, version))
    for child in node.get("children", []):
        packages(child, found)


tree = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
found = set()
packages(tree, found)
requests = [{"package": {"ecosystem": "Maven", "name": f"{g}:{a}"}, "version": v}
            for g, a, v in sorted(found)]
vulnerabilities = []
for start in range(0, len(requests), 100):
    payload = json.dumps({"queries": requests[start:start + 100]}).encode()
    req = urllib.request.Request("https://api.osv.dev/v1/querybatch", data=payload,
                                 headers={"Content-Type": "application/json", "User-Agent": "SmartStock-security-audit/1.0"})
    with urllib.request.urlopen(req, timeout=60) as response:
        batch = json.load(response).get("results", [])
    for query, result in zip(requests[start:start + 100], batch):
        for vuln in result.get("vulns", []):
            vulnerabilities.append({"package": query["package"]["name"], "version": query["version"],
                                    "id": vuln.get("id"), "summary": vuln.get("summary"),
                                    "aliases": vuln.get("aliases", [])})
report = {"source": "OSV API", "exact_versions_scanned": len(requests), "vulnerabilities": vulnerabilities}
Path(sys.argv[2]).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
print(json.dumps({"exact_versions_scanned": len(requests), "vulnerability_count": len(vulnerabilities),
                  "report": sys.argv[2]}, indent=2))
