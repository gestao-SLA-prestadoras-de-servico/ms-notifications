#!/usr/bin/env python3
"""Resume o relatório do PIT (mutations.xml) em Markdown: escore por classe e lista de mutantes sobreviventes."""
import collections
import sys
import xml.etree.ElementTree as ET

caminho = sys.argv[1] if len(sys.argv) > 1 else "target/pit-reports/mutations.xml"
raiz = ET.parse(caminho).getroot()

por_classe = collections.defaultdict(collections.Counter)
sobreviventes = []
for m in raiz.findall("mutation"):
    classe = m.find("mutatedClass").text.split(".")[-1].split("$")[0]
    status = m.get("status")
    por_classe[classe][status] += 1
    por_classe["TOTAL"][status] += 1
    if status in ("SURVIVED", "NO_COVERAGE"):
        sobreviventes.append((classe, status, m.find("mutatedMethod").text, int(m.find("lineNumber").text), m.find("description").text))


def linha(nome, c):
    total = sum(c.values())
    mortos = c["KILLED"] + c["TIMED_OUT"]
    escore = 100 * mortos / total if total else 0
    return f"| {nome} | {total} | {mortos} | {c['SURVIVED']} | {c['NO_COVERAGE']} | {escore:.0f}% |"


print("## Testes de mutação (PIT)\n")
print("| Classe | Mutantes | Mortos | Sobreviventes | Sem cobertura | Escore |")
print("| --- | ---: | ---: | ---: | ---: | ---: |")
for nome in sorted(k for k in por_classe if k != "TOTAL"):
    print(linha(nome, por_classe[nome]))
print(linha("**Total**", por_classe["TOTAL"]))

if sobreviventes:
    print("\n<details><summary>Mutantes sobreviventes e sem cobertura</summary>\n")
    print("| Classe | Situação | Método | Linha | Mutação |")
    print("| --- | --- | --- | ---: | --- |")
    for classe, status, metodo, numero, descricao in sorted(sobreviventes):
        print(f"| {classe} | {status} | {metodo} | {numero} | {descricao} |")
    print("\n</details>")
