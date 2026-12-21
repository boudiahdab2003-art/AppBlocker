"""Build app/src/main/assets/adult_hosts.bin: the big adult and paid-sex site list, as hashes.

    python tools/build_adult_hosts.py refresh --cache DIR   # new names from the public lists
    python tools/build_adult_hosts.py add FILE              # names of our own, one per line
    python tools/build_adult_hosts.py remove HOST...        # take a wrong entry out
    python tools/build_adult_hosts.py check HOST...         # is it listed?

The asset is five bytes per site, the start of the SHA-256 of its name, sorted; AdultHostList.kt
reads it. The names are not kept anywhere in this repository, which is public, on purpose: a list
of these sites is a directory of them. So `refresh` and `add` only ever ADD to what is there, and
anything `remove` takes out is remembered as a hash in adult_hosts_allowed.txt beside this script,
so that a later refresh does not bring it back.

What `refresh` takes, and why it can be trusted with a block that locks a browser for hours:
  - StevenBlack's two porn lists (MIT), and the Block List Project's porn list (MIT) where OISD's
    NSFW list names the same site. The Block List Project alone has 950,000 unreviewed names.
  - German, Austrian and Swiss names from the Block List Project that Cloudflare's family DNS
    itself refuses, because the public lists hardly know the German sites.
  - Only names that are a site of their own. A blog on a shared host never brings in the host.
  - A site anybody visits (Tranco's top million) must also be refused by a family DNS filter,
    Cloudflare's or CleanBrowsing's, unless its own name says what it is. That is what throws out
    the picture hosts and content networks which the public lists are full of.
  - A site hardly anybody visits must say what it is in its own name. The tail of the lists is
    old addresses that a restaurant or a hotel has bought since, and nobody would report it.
  - Never a name about stopping: quitting, recovery, sexual health. He may need those sites most.
"""
import argparse, csv, hashlib, json, re, socket, struct, random, sys, urllib.request, zipfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSET = ROOT / 'app/src/main/assets/adult_hosts.bin'
ALLOWED = Path(__file__).resolve().parent / 'adult_hosts_allowed.txt'
WIDTH = 5  # AdultHostList.WIDTH

GH = 'https://raw.githubusercontent.com/'
SOURCES = {
    'clef.txt': GH + 'StevenBlack/hosts/master/extensions/porn/clefspeare13/hosts',
    'sinf.txt': GH + 'StevenBlack/hosts/master/extensions/porn/sinfonietta/hosts',
    'blp.txt': GH + 'blocklistproject/Lists/master/alt-version/porn-nl.txt',
    'oisd.txt': 'https://nsfw.oisd.nl/domainswild2',
    'tranco.zip': 'https://tranco-list.eu/top-1m.csv.zip',
}
CLOUDFLARE_FAMILY, CLEANBROWSING_ADULT = '1.1.1.3', '185.228.168.10'
HOST = re.compile(r'^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$')
SECOND_LEVEL = {'co', 'com', 'org', 'net', 'gov', 'ac', 'edu'}
SAYS_SO = re.compile(r'porn|sex|xxx|escort|hentai|huren|nutten|fick|xnxx|hamster|xvideo|fuck|milf')
SAYS_SO_TAIL = re.compile(SAYS_SO.pattern + r'|nude|naked|nackt|tits|titten|boob|cock|pussy|erot|adult|fetish|bdsm|'
                          r'slut|xvid|fap|cumshot|creampie|swinger|voyeur|bondage|fkk|lesb|shemale|tranny|ladyboy|'
                          r'gangbang|blowjob|handjob|webcam|camgirl|livecam|whore|dildo|kink|femdom|cuckold|hotwife|'
                          r'jizz|orgy|orgasm|spank|upskirt|gloryhole|bigass|bigdick|horny|bukkake|deepthroat|'
                          r'interracial|incest|onlyfans|thot|nsfw|rule34|callgirl|bordell|laufhaus|hobbyhure')
NOT_SEX = re.compile(r'essex|sussex|unisex|cockpit|cocktail|cockatoo|peacock|hancock|hitchcock')
HELP = re.compile(r'(stop|anti|quit|against|end|no|fight)-?(the-?)?porn|nofap|recovery|rehab|anonymous|safe-?sex|'
                  r'sex-?ed\b|sex-?educat|sexual-?health|sexologi|aidshilfe|counsel')
GERMAN = re.compile(r'escort|hure|nutte|ladies|bordell|laufhaus|callgirl|callboy|erotik|puff|eros|domina|'
                    r'saunaclub|fkk|sex|fick|porn|intim|modelle|rotlicht|poppen|bums|tabulos|titten|nackt|'
                    r'bizarr|massage|taschengeld|lust|geil|cam')


def key(name): return hashlib.sha256(name.encode()).digest()[:WIDTH]


def load():
    b = ASSET.read_bytes() if ASSET.exists() else b''
    return {b[i:i + WIDTH] for i in range(0, len(b), WIDTH)}


def allowed():
    if not ALLOWED.exists(): return set()
    lines = (l.split('#')[0].strip() for l in ALLOWED.read_text(encoding='utf-8').splitlines())
    return {bytes.fromhex(l) for l in lines if l}


def save(keys):
    keys = keys - allowed()
    ASSET.write_bytes(b''.join(sorted(keys)))
    print(f'{len(keys):,} sites, {ASSET.stat().st_size:,} bytes')


def clean(name):
    name = name.strip().lower().rstrip('.')
    name = name[4:] if name.startswith('www.') else name
    return name if HOST.match(name) else None


def names(path):
    out = set()
    for line in path.read_text(encoding='utf-8', errors='ignore').splitlines():
        parts = line.split('#')[0].split()
        host = clean(parts[-1]) if parts else None
        if host: out.add(host)
    return out


def own_site(host):
    """A site of its own: example.com or example.co.uk, not somebody's page on a shared host."""
    p = host.split('.')
    return len(p) == 2 or (len(p) == 3 and p[1] in SECOND_LEVEL and len(p[2]) == 2)


def lookup(host, server, timeout=2.0, tries=2):
    """The DNS answer code and addresses, or (None, []) when nothing came back."""
    for _ in range(tries):
        qid = random.randrange(65536)
        ask = struct.pack('>HHHHHH', qid, 0x100, 1, 0, 0, 0)
        ask += b''.join(bytes([len(x)]) + x.encode() for x in host.split('.')) + b'\0\0\1\0\1'
        with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
            s.settimeout(timeout)
            try:
                s.sendto(ask, (server, 53))
                d = s.recvfrom(4096)[0]
            except OSError:
                continue
        if len(d) >= 12 and struct.unpack('>H', d[:2])[0] == qid:
            return d[3] & 15, d[len(ask):]
    return None, b''


def refused(host):
    """Whether a family filter refuses [host]; None when neither gave a clear answer."""
    code, rest = lookup(host, CLOUDFLARE_FAMILY)
    if code == 0 and rest.endswith(b'\0\0\0\0'): return True
    live = code == 0 and bool(rest)
    if not live: return None
    code, _ = lookup(host, CLEANBROWSING_ADULT)
    return True if code == 3 else False if code == 0 else None


def refresh(cache):
    cache.mkdir(parents=True, exist_ok=True)
    for file, url in SOURCES.items():
        if not (cache / file).exists():
            print('downloading', file)
            urllib.request.urlretrieve(url, cache / file)
    blp, oisd = names(cache / 'blp.txt'), names(cache / 'oisd.txt')
    base = {h for h in names(cache / 'clef.txt') | names(cache / 'sinf.txt') | (blp & oisd) if own_site(h)}
    if len(base) < 100_000: sys.exit(f'only {len(base):,} names came back; a source has moved. Nothing written.')
    with zipfile.ZipFile(cache / 'tranco.zip') as z:
        with z.open(z.namelist()[0]) as f:
            visited = {row[1] for row in csv.reader(l.decode() for l in f)}
    german = {h for h in blp - base if own_site(h) and h.rsplit('.', 1)[1] in ('de', 'at', 'ch') and GERMAN.search(h)}
    doubtful = {h for h in base if h in visited}
    # Answers are kept in the cache folder, so a run that is stopped goes on where it was.
    store = cache / 'answers.json'
    answers = json.loads(store.read_text()) if store.exists() else {}
    ask = sorted((doubtful | german) - answers.keys())
    print(f'{len(base):,} names, {len(doubtful):,} visited, {len(german):,} German; asking DNS about {len(ask):,}')
    for i in range(0, len(ask), 2000):
        part = ask[i:i + 2000]
        with ThreadPoolExecutor(60) as pool: answers.update(zip(part, pool.map(refused, part)))
        store.write_text(json.dumps(answers))
        print(f'  {min(i + 2000, len(ask)):,}')
    says = lambda h, words: bool(words.search(NOT_SEX.sub('', h)))
    take = {h for h in doubtful if answers[h] or says(h, SAYS_SO)}
    take |= {h for h in base - doubtful if answers.get(h) or says(h, SAYS_SO_TAIL)}
    print(f'{len(base) - len(take):,} left out as not proven')
    take |= {h for h in german if answers[h]}
    take = {h for h in take if not HELP.search(h)}
    print(f'{len(take):,} taken')
    save(load() | {key(h) for h in take})


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest='do', required=True)
    sub.add_parser('refresh').add_argument('--cache', type=Path, required=True)
    sub.add_parser('add').add_argument('file', type=Path)
    for c in ('remove', 'check'): sub.add_parser(c).add_argument('host', nargs='+')
    a = ap.parse_args()
    if a.do == 'refresh': refresh(a.cache)
    elif a.do == 'add': save(load() | {key(h) for h in names(a.file)})
    elif a.do == 'remove':
        gone = [key(clean(h) or sys.exit(f'not a host name: {h}')) for h in a.host]
        with ALLOWED.open('a', encoding='utf-8', newline='\n') as f:
            f.writelines(k.hex() + '\n' for k in gone if k not in allowed())
        save(load() - set(gone))
    else:
        have = load()
        for h in a.host:
            p = (clean(h) or h).split('.')
            hit = any(key('.'.join(p[i:])) in have for i in range(len(p) - 1))
            print(h, 'listed' if hit else 'not listed')


if __name__ == '__main__':
    main()
