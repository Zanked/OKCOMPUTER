"""Старый мир на новых модах. Два запуска настоящего сервера NeoForge в одной папке:
   fill  — со старыми jar: ставит все блоки, кладёт все вещи, зовёт всех существ и пишет, что где лежит;
   check — с новыми jar: смотрит, что всё на месте под новыми именами и с тем же содержимым."""
import gzip, json, os, re, struct, subprocess, sys, threading, time, zipfile

OLD = ['gruppa', 'garderob', 'vyveski', 'garage', 'marshrut', 'zhiteli', 'cash', 'poyavlenie']
NS = dict(gruppa='soundgarden', garderob='my_closet', vyveski='neon_and_wood', garage='city_garage', marshrut='city_vehicles', zhiteli='npc_live', cash='city_coins', poyavlenie='cinematic_spawn')
PATHS = {'garage:shmel': 'city_garage:bumblebee', 'garage:flamingo': 'city_garage:bumblebee', 'garage:bizon': 'city_garage:bison', 'garage:velo': 'city_garage:bicycle', 'garage:moto': 'city_garage:motorcycle', 'gruppa:pult': 'soundgarden:podium'}


def new(s):
    for a, b in PATHS.items(): s = re.sub(r'\b%s\b' % re.escape(a), b, s)
    return re.sub(r'\b(%s):(?=[a-z])' % '|'.join(OLD), lambda m: NS[m[1]] + ':', s).replace('song.gruppa.', 'song.soundgarden.')


class Server:
    def __init__(self, log):
        self.out, self.path = [], log
        self.p = subprocess.Popen(['bash', 'run.sh', 'nogui'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding='utf8', errors='replace')
        threading.Thread(target=self.read, daemon=True).start()
        self.wait(lambda: any('Done (' in l for l in self.out), 300)

    def read(self):
        with open(self.path, 'w') as f:
            for l in self.p.stdout:
                self.out.append(l.rstrip('\n')); f.write(l); f.flush()

    def wait(self, ok, sec):
        t = time.time()
        while time.time() - t < sec and not ok() and self.p.poll() is None: time.sleep(0.2)
        if not ok(): print('\n'.join(self.out[-60:])); sys.exit('server: waited in vain')

    n = 0
    def run(self, cmds):
        """Команды и всё, что сервер ответил, до нашей метки."""
        Server.n += 1
        mark, at = 'MARK%d' % Server.n, len(self.out)
        for c in cmds: self.p.stdin.write(c + '\n')
        self.p.stdin.write('say %s\n' % mark); self.p.stdin.flush()
        self.wait(lambda: any(mark in l for l in self.out[at:]), 120)
        return [re.sub(r'^.*?\]: ', '', l) for l in self.out[at:]]

    def stop(self):
        self.p.stdin.write('stop\n'); self.p.stdin.flush(); self.p.wait(120)


def names():
    """Блоки, вещи и существа — из файлов внутри старых jar."""
    blocks, items, ents = [], [], []
    for j in sorted(os.listdir('mods')):
        z = zipfile.ZipFile('mods/' + j)
        for n in z.namelist():
            m = re.fullmatch(r'assets/(\w+)/blockstates/(\w+)\.json', n)
            if m and m[1] in OLD: blocks.append(m[1] + ':' + m[2])
            m = re.fullmatch(r'assets/(\w+)/lang/en_us\.json', n)
            if m and m[1] in OLD:
                for k in json.loads(z.read(n)):
                    q = re.fullmatch(r'(item|block|entity)\.(\w+)\.(\w+)', k)
                    if q and q[2] in OLD: (ents if q[1] == 'entity' else items).append(q[2] + ':' + q[3])
    return sorted(set(blocks)), sorted(set(items)), sorted(set(ents))


def nbt(o):
    def name(s): b = s.encode(); return struct.pack('>H', len(b)) + b
    def tag(v):
        if isinstance(v, dict): return 10
        if isinstance(v, list): return 9
        if isinstance(v, tuple): return 11
        if isinstance(v, str): return 8
        return {'i': 3, 'l': 4}[v.k]
    def pay(v):
        t = tag(v)
        if t == 10: return b''.join(bytes([tag(x)]) + name(k) + pay(x) for k, x in v.items()) + b'\0'
        if t == 9: return bytes([tag(v[0]) if v else 0]) + struct.pack('>i', len(v)) + b''.join(map(pay, v))
        if t == 11: return struct.pack('>i', len(v)) + b''.join(struct.pack('>i', x) for x in v)
        if t == 8: return name(v)
        return struct.pack('>i' if t == 3 else '>q', v.v)
    return gzip.compress(b'\x0a\0\0' + pay(o))


class N:
    def __init__(s, k, v): s.k, s.v = k, v


ITEMS = ['cash:card_gold[cash:card={owner:[I;1,2,3,4],name:"Tester"}]', 'garage:velo[garage:paint=3]', 'garage:shmel[garage:paint=4,garage:fuel=0.25f]', 'vyveski:sign_kit[vyveski:sign_text={text:"CAFE",style:"neon",color:4,center:1b}]',
         'vyveski:artist_box[vyveski:painting_choice="vyveski:munch_scream"]', 'marshrut:ticket[marshrut:ticket={from:1,to:2,from_name:"A",to_name:"B",number:7,color:3,paid:5L}]',
         'minecraft:bundle[bundle_contents=[{id:"cash:bill_100",count:2},{id:"garderob:hoodie_top",count:1}]]']
PICS = ['klimt_kiss', 'munch_scream', 'hokusai_great_wave']


def plan(s):
    blocks, items, ents = names()
    if s: s.run(['forceload add 0 0 111 111'])
    where = {}
    for i, b in enumerate(blocks): where['B', i] = (b, 2 + i % 24 * 4, -50, 2 + i // 24 * 4)
    for i, e in enumerate(ents): where['E', i] = (e, 4 + i % 12 * 8, -40, 60 + i // 12 * 8)
    return blocks, items, ents, where


def look(s, blocks, items, ents, where, f):
    """Что видно в мире: ответы команд одинаковы до и после переименования."""
    c = []
    for (k, i), (n, x, y, z) in where.items():
        if k == 'B': c += ['execute if block %d %d %d %s run say B %s' % (x, y, z, f(n), n)]
        else: c += ['execute if entity @e[tag=e%d,type=%s] run say E %s' % (i, f(n), n)]
    all_items = items + ITEMS
    for i, n in enumerate(all_items): c.append('execute if items block %d -50 90 container.%d %s run say I %s' % (2 + i // 27 * 2, i % 27, f(n), n))
    for i, n in enumerate(PICS): c.append('execute if entity @e[type=painting,tag=p%d,nbt={variant:"%s"}] run say P %s' % (i, f('vyveski:' + n), n))
    c.append('execute if items entity @e[tag=frame] contents %s run say FRAME' % f('garage:moto'))
    seen = {l.split('] ', 1)[1] for l in s.run(c) if '[Server] ' in l and 'MARK' not in l}
    data = {}
    for (k, i), (n, x, y, z) in where.items():
        r = s.run(['data get block %d %d %d' % (x, y, z) if k == 'B' else 'data get entity @e[tag=e%d,limit=1]' % i])
        r = [l for l in r if 'following' in l]
        if r: data[k + ' ' + n] = r[0].split('data: ', 1)[1]
    for i in range((len(all_items) + 26) // 27):
        r = [l for l in s.run(['data get block %d -50 90' % (2 + i * 2)]) if 'following' in l]
        data['chest %d' % i] = r[0].split('data: ', 1)[1] if r else ''
    for t in ('suit', 'frame', 'p0'):
        r = [l for l in s.run(['data get entity @e[tag=%s,limit=1]' % t]) if 'following' in l]
        data[t] = r[0].split('data: ', 1)[1] if r else ''
    return seen, data


if sys.argv[1] == 'fill':
    s = Server('fill.log')
    blocks, items, ents, where = plan(s)
    print(len(blocks), 'blocks', len(items), 'items', len(ents), 'creatures', ents)
    c = ['gamerule doMobSpawning false', 'gamerule randomTickSpeed 0', 'gamerule doDaylightCycle false']
    for (k, i), (n, x, y, z) in where.items():
        if k == 'B': c += ['fill %d %d %d %d %d %d stone' % (x, y - 1, z, x, y - 1, z), 'setblock %d %d %d %s' % (x, y, z, n)]
        else: c += ['fill %d %d %d %d %d %d stone' % (x - 2, y - 1, z - 2, x + 2, y - 1, z + 2), 'summon %s %d %d %d {Tags:["e%d"],PersistenceRequired:1b}' % (n, x, y, z, i)]
    for i, n in enumerate(items + ITEMS):
        if i % 27 == 0: c.append('setblock %d -50 90 chest' % (2 + i // 27 * 2))
        c.append('item replace block %d -50 90 container.%d with %s' % (2 + i // 27 * 2, i % 27, n))
    c.append('fill 2 -50 100 60 -40 100 stone')
    for i, n in enumerate(PICS): c.append('summon painting %d -45 101 {Tags:["p%d"],facing:0b,variant:"vyveski:%s"}' % (8 + i * 12, i, n))
    c.append('summon item_frame 50 -45 101 {Tags:["frame"],Facing:3b,Item:{id:"garage:moto",count:1}}')
    c.append('summon armor_stand 4 -50 96 {Tags:["suit"],NoGravity:1b,"neoforge:attachments":{"garderob:outfit":{worn:[{id:"garderob:hoodie_head",count:1},{id:"garderob:hoodie_top",count:1},{},{id:"garderob:bag_bear",count:1}],hood:0b}}}')
    bad = [l for l in s.run(c) if re.search(r'Unknown|Invalid|Incorrect|Expected|<--\[HERE\]|Malformed|Could not|Unable', l)]
    print('refused:', bad[:20])
    time.sleep(3)
    seen, data = look(s, blocks, items, ents, where, lambda n: n)
    s.run(['save-all flush'])
    s.stop()
    json.dump(dict(names=[blocks, items, ents], where=[[k, i, *v] for (k, i), v in where.items()], seen=sorted(seen), data=data), open('before.json', 'w'))
    print('seen in the old world:', len(seen), 'of', len(where) + len(items) + len(ITEMS) + len(PICS) + 1)
    bank = {'data': {'accounts': [{'id': (1, 2, 3, 4), 'cents': N('l', 123456), 'pin': 'x', 'name': 'Tester', 'log': [], 'logged': N('l', 0)}]}, 'DataVersion': N('i', 3955)}
    open('world/data/cash_bank.dat', 'wb').write(nbt(bank))
    for n, d in (('marshrut_taxi', {'asphalt': ['cash:atm_sky', 'minecraft:stone'], 'places': [], 'next': N('i', 5), 'trips': N('i', 9)}), ('marshrut_rails', {'next': N('i', 3)})):
        if not os.path.exists('world/data/%s.dat' % n): open('world/data/%s.dat' % n, 'wb').write(nbt({'data': d, 'DataVersion': N('i', 3955)}))
    os.makedirs('world/gruppa', exist_ok=True); open('world/gruppa/0123456789abcdef.ogg', 'wb').write(b'OggS')
    print('data files:', sorted(os.listdir('world/data')))
else:
    b = json.load(open('before.json'))
    was = {f: open('world/data/' + f, 'rb').read() for f in os.listdir('world/data')}
    s = Server('check.log')
    blocks, items, ents = b['names']
    where = {(k, i): (n, x, y, z) for k, i, n, x, y, z in b['where']}
    s.run(['forceload query'])
    time.sleep(5)
    seen, data = look(s, blocks, items, ents, where, new)
    fails = []
    lost = sorted(set(b['seen']) - seen)
    if lost: fails.append('lost: %s' % lost)
    skip = re.compile(r'(Age|Air|TicksFrozen|PortalCooldown|FallDistance|OnGround|Motion|Pos|Rotation|HurtTime|HurtByTimestamp|DeathTime|cooldown|[a-z]*[tT]ime): ?(\[[^\]]*\]|[^,}]*)')
    diff = 0
    for k, v in b['data'].items():
        a, n = skip.sub(r'\1', new(v)), skip.sub(r'\1', data.get(k, ''))
        if sorted(re.split(r'[,{}]\s*', a)) != sorted(re.split(r'[,{}]\s*', n)):
            diff += 1
            print('DIFF', k, '\n  was', a[:700], '\n  now', n[:700])
    print('compared', len(b['data']), 'contents,', diff, 'differ')
    if diff: fails.append('%d contents differ' % diff)
    text = '\n'.join(data.values())
    left = re.findall(r'\b(?:%s):[a-z_]+' % '|'.join(OLD), text)
    if left: fails.append('old names are still there: %s' % sorted(set(left))[:20])
    print('data files:', sorted(os.listdir('world/data')))
    for a, n in (('cash_bank', 'city_coins_bank'), ('marshrut', 'city_vehicles'), ('marshrut_taxi', 'city_vehicles_taxi'), ('marshrut_rails', 'city_vehicles_rails'), ('zhiteli_journal', 'npc_live_journal')):
        if a + '.dat' not in was: print('(no %s in the old world)' % a)
        elif not os.path.exists('world/data/%s.dat' % n): fails.append('%s was not carried over' % a)
    if not os.path.exists('world/soundgarden/0123456789abcdef.ogg') or os.path.exists('world/gruppa'): fails.append('songs of the world have not moved')
    s.run(['save-all flush'])
    s.stop()
    for l in s.out:
        if re.search(r'/ERROR\]|Exception|Unknown registry|Missing', l): print('LOG', l[:300])
    print('seen in the new world:', len(seen), 'of', len(b['seen']))
    for f in fails: print('FAILED', f)
    print('OLD WORLD', 'FAILED' if fails else 'OK')
    sys.exit(bool(fails))
