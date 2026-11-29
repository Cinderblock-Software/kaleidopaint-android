#!/usr/bin/env python3
# Android port © 2026 Cinderblock Software, GPLv3+. See LICENSE.
"""Read-only app-resource parity audit; writes reports under docs/parity-audit."""
import ast,json,subprocess,re,xml.etree.ElementTree as E
import argparse
from pathlib import Path
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--output-dir", default="docs/parity-audit")
output=Path(parser.parse_args().output_dir)
output.mkdir(parents=True,exist_ok=True)
p=Path('tools/port/import_localizations.py');tree=ast.parse(p.read_text());m={}
for n in tree.body:
 if isinstance(n,ast.Assign):
  for t in n.targets:
   if isinstance(t,ast.Name) and t.id in ['MAPPING','REUSED_KEYS']:m.update(ast.literal_eval(n.value))
def upstream(loc):
 paths=[Path('upstream/Shared/Geometry Games - Swift/Geometry Games localizable strings')/(loc+'.lproj')/'GeometryGamesLocalizable.strings',Path('upstream/Source - SwiftUI/KaleidoPaint/localizations/strings')/(loc+'.lproj')/'Localizable.strings']
 out={}
 for p in paths:out.update(json.loads(subprocess.check_output(['plutil','-convert','json','-o','-',str(p)])))
 return out
def values(folder):
 def unq(s):
  if s.startswith('"') and s.endswith('"'):s=s[1:-1]
  return s.replace('\\n','\n').replace("\\'", "'").replace('\\"','"').replace('\\u00A0','\u00a0')
 return {x.attrib['name']:unq(x.text or '') for x in E.parse(Path('app/src/main/res')/folder/'strings.xml').getroot()}
all=[]
for loc,folder in [('en','values'),('de','values-de'),('fr','values-fr'),('ja','values-ja')]:
 a=values(folder);u=upstream(loc)
 rows=[]
 for key,v in a.items():
  source=m.get(key);old=u.get(source,'') .replace('%@','%1$s')
  row={'androidKey':key,'android':v,'upstreamKey':source,'upstream':old if source else None,'equal':v==old if source else None}
  rows.append(row)
 all.append({'locale':loc,'rows':rows})
(output/'strings.json').write_text(json.dumps(all,ensure_ascii=False,indent=2)+'\n')
lines=['# English resource inventory','', 'Every base string, including accessibility-only and unused resources. Blank upstream means Android-authored or system text; see the main audit for whether the string is actually displayed.','', '| Android key | Android English | Upstream key | Upstream English | Comparison |','|---|---|---|---|---|']
def esc(s):return (s or '—').replace('|','\\|').replace('\n',' / ')
for r in all[0]['rows']:lines.append('| '+' | '.join([esc(r['androidKey']),esc(r['android']),esc(r['upstreamKey']),esc(r['upstream']), 'same' if r['equal'] else ('DIFF' if r['upstreamKey'] else 'Android-specific/unmapped')])+' |')
(output/'english-strings.md').write_text('\n'.join(lines)+'\n')
for locale in all:
 diffs=[x for x in locale['rows'] if x['equal'] is False];print(locale['locale'],len(diffs),'mapped differences');print(json.dumps(diffs,ensure_ascii=False,indent=2) if locale['locale']=='en' else '')
