"""Checks the released (remapped) Fabric jar for interface methods that only work in development.

    python scripts/check_remap.py [path/to/lazystorage-fabric-*.jar]

On Fabric, Minecraft's names are remapped in the released jar (getBlockPos -> method_11016) but our own names
aren't. So if one of our interfaces declares a method that a class only gets from Minecraft by inheritance (e.g.
NetworkMember.getBlockPos() satisfied by BlockEntity.getBlockPos()), it works in dev and throws AbstractMethodError
in a real install. This finds such methods: every abstract method of a com.lazystorage interface must be declared by
the implementing class, one of its superclasses in our jar, or a default method.

Needs the JDK's javap (JAVA_HOME or PATH). Exits non-zero when it finds a problem.
"""
import glob
import os
import re
import shutil
import subprocess
import sys
import zipfile

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')


def javap_path():
    home = os.environ.get('JAVA_HOME')
    if home:
        for name in ('javap', 'javap.exe'):
            candidate = os.path.join(home, 'bin', name)
            if os.path.exists(candidate):
                return candidate
    found = shutil.which('javap')
    if not found:
        sys.exit('javap not found: set JAVA_HOME to a JDK')
    return found


def find_jar():
    if len(sys.argv) > 1:
        return sys.argv[1]
    jars = [j for j in glob.glob(os.path.join(ROOT, 'fabric', 'build', 'libs', 'lazystorage-fabric-*.jar'))
            if not j.endswith(('-sources.jar', '-javadoc.jar'))]
    if not jars:
        sys.exit('No Fabric jar found: run ./gradlew build first')
    return max(jars, key=os.path.getmtime)


HEADER = re.compile(r'^(?:public |final |abstract |private |protected |static |sealed |non-sealed )*'
                    r'(class|interface|enum|record) ([\w.$]+)(?: extends ([\w.$<>, ?]+?))?(?: implements ([\w.$<>, ?]+?))? \{')
METHOD = re.compile(r'^\s+(?P<mods>(?:[\w]+ )*)(?:<[^>]+> )?[\w.$<>\[\], ?]+ (?P<name>[\w$]+)\((?P<args>[^)]*)\)')


def strip_generics(name):
    out, depth = '', 0
    for ch in name:
        if ch == '<':
            depth += 1
        elif ch == '>':
            depth -= 1
        elif depth == 0:
            out += ch
    return out.strip()


def parse(javap_out):
    """class name -> {kind, super, interfaces, methods: {name/argc: is_abstract}}"""
    classes, current = {}, None
    for line in javap_out.splitlines():
        m = HEADER.match(line.strip() + (' {' if not line.strip().endswith('{') else ''))
        if line.strip().startswith(('public', 'final', 'abstract', 'class', 'interface', 'enum', 'record',
                                    'private', 'protected', 'static', 'sealed')) and m and line.strip().endswith('{'):
            kind, name, ext, impl = m.groups()
            interfaces = []
            if kind == 'interface' and ext:
                interfaces += [strip_generics(x) for x in strip_generics(ext).split(',')]
                ext = None
            if impl:
                interfaces += [strip_generics(x) for x in strip_generics(impl).split(',')]
            current = {'kind': kind, 'super': strip_generics(ext) if ext else None,
                       'interfaces': [i.strip() for i in interfaces if i.strip()], 'methods': {}}
            classes[name] = current
            continue
        if current is None:
            continue
        mm = METHOD.match(line)
        if mm and not line.strip().startswith('//'):
            args = mm.group('args').strip()
            argc = 0 if not args else args.count(',') + 1
            mods = mm.group('mods')
            is_abstract = 'abstract' in mods or (current['kind'] == 'interface' and 'default' not in mods
                                                 and 'static' not in mods and 'private' not in mods)
            current['methods'][f"{mm.group('name')}/{argc}"] = is_abstract
    return classes


def main():
    jar = find_jar()
    with zipfile.ZipFile(jar) as zf:
        names = [n[:-6].replace('/', '.') for n in zf.namelist()
                 if n.startswith('com/lazystorage/') and n.endswith('.class')]
    out = subprocess.run([javap_path(), '-p', '-cp', jar] + names, capture_output=True, text=True, check=True).stdout
    classes = parse(out)

    def declared(cls, key, seen=None):
        """Whether cls or a superclass/superinterface in our jar declares key concretely (or as a default)."""
        seen = seen or set()
        if cls in seen or cls not in classes:
            return False
        seen.add(cls)
        info = classes[cls]
        if key in info['methods'] and not info['methods'][key]:
            return True
        if info['super'] and declared(info['super'], key, seen):
            return True
        return any(declared(i, key, seen) for i in info['interfaces'])

    problems = []
    for cls, info in classes.items():
        if info['kind'] == 'interface' or 'abstract' in out.split(cls, 1)[0][-40:]:
            continue
        for iface in info['interfaces']:
            if not iface.startswith('com.lazystorage.') or iface not in classes:
                continue
            for key, is_abstract in classes[iface]['methods'].items():
                if is_abstract and not declared(cls, key):
                    problems.append(f'{cls} does not declare {iface}.{key.split("/")[0]}() '
                                    f'(only inherited from Minecraft? that breaks after remapping)')
    if problems:
        print('\n'.join(problems))
        sys.exit(1)
    print(f'OK: {os.path.basename(jar)}: every com.lazystorage interface method is implemented by name '
          f'({len(classes)} classes checked)')


if __name__ == '__main__':
    main()
