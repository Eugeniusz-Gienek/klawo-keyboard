#!/usr/bin/env python3
"""Makes app/src/main/assets/commands.txt: commands for the bar in terminals.

    git clone --depth 1 https://github.com/tldr-pages/tldr
    python3 tools/commands.py tldr app/src/main/assets/commands.txt

Names, subcommands and options come from the tldr pages (CC BY 4.0, https://github.com/tldr-pages/tldr),
what most people type most often is the lists below. Format, one command per line:

    name <tab> systems <tab> rank <tab> options
    <space>subcommand <tab> systems <tab> options        one space per level, the most common ones first

systems: l Linux, m macOS, w Windows, a Android
"""
import collections
import os
import re
import sys

# What gets typed all the time, most common first.
EVERYDAY = """
ls cd sudo cat nano cp mv rm mkdir grep ssh exit clear less tail head top htop df du ps kill systemctl journalctl git
docker apt curl wget man find chmod chown tar ping ip vim vi echo history pwd touch ln scp rsync mc tmux screen
reboot shutdown free uptime uname whoami which mount umount lsblk dd sed awk sort uniq wc diff xargs watch tee
apt-get dnf yum pacman emerge equery eselect rc-service rc-update zypper apk snap flatpak dpkg rpm portageq emaint
dispatch-conf etc-update genkernel qlist qfile layman docker-compose podman kubectl helm python python3 pip pip3 npm
node yarn npx make cmake gcc cargo rustc go java mvn gradle php composer ruby gem perl sftp nc netstat ss lsof dmesg
lspci lsusb lscpu lsmod modprobe hostnamectl timedatectl localectl loginctl crontab passwd useradd usermod userdel
groupadd groups id su export alias source env type file stat ncdu tree zip unzip gzip gunzip xz bzip2 7z killall
pkill pgrep jobs bg fg nohup time date cal sleep seq cut tr paste printf openssl gpg ssh-keygen ssh-copy-id ssh-add
ufw iptables nft firewall-cmd nmap dig nslookup host traceroute mtr whois tcpdump ethtool nmcli ifconfig iwconfig iw
wg wg-quick route arp fdisk parted gdisk mkfs mkfs.ext4 mkswap swapon swapoff fsck blkid smartctl hdparm btrfs zfs zpool
lvm pvs vgs lvs mdadm cryptsetup badblocks sync fstrim qm pct pveam pvesh pvesm pveversion pvecm vzdump proxmox-backup-client
virsh qemu-img nvidia-smi ollama ffmpeg ffprobe yt-dlp mpv vlc convert magick exiftool jq yq bat rg fd fzf eza exa btop iotop
iftop nethogs iostat vmstat sar strace ltrace gdb ldd objdump strings hexdump xxd md5sum sha256sum sha1sum base64
update-grub grub-install grub-mkconfig dracut update-initramfs mkinitcpio sysctl ulimit nice renice ionice chroot
visudo chsh vimdiff nvim emacs micro ed gh glab svn hg tig lazygit adb fastboot mysql mariadb psql pg_dump mysqldump
sqlite3 redis-cli mongosh nginx apachectl certbot caddy ansible ansible-playbook terraform vagrant packer aws az gcloud
rclone restic borg duplicity mosh telnet ftp lftp aria2c w3m lynx mail mutt screenfetch neofetch fastfetch figlet cowsay
unset set read test true false basename dirname realpath readlink mktemp tac nl fold column comm join split shred
at batch logrotate logger last lastlog w who users hostname dmidecode inxi lshw sensors pkg poweroff halt init
""".split()

# Subcommands in the order people need them. The rest follows as in the pages.
FIRST = {
    'git': 'status add commit push pull checkout diff log clone branch fetch merge stash switch restore rebase reset show '
           'remote tag init config rm mv cherry-pick revert blame grep clean submodule worktree bisect reflog',
    'docker': 'ps images run exec logs compose build pull push stop start restart rm rmi inspect stats top cp tag network volume '
              'container image system login info version',
    'docker compose': 'up down logs ps pull build restart exec stop start config run top rm',
    'docker-compose': 'up down logs ps pull build restart exec stop start config run top rm',
    'docker system': 'prune df info events',
    'systemctl': 'status restart start stop enable disable reload daemon-reload edit cat list-units list-timers list-unit-files '
                 'is-active is-enabled is-failed mask unmask show kill reset-failed reboot poweroff suspend get-default set-default',
    'apt': 'update upgrade install remove search autoremove full-upgrade purge list show edit-sources autoclean clean',
    'apt-get': 'update upgrade install remove autoremove dist-upgrade purge source build-dep autoclean clean',
    'apt-cache': 'search show policy depends rdepends',
    'dnf': 'install upgrade remove search info list autoremove history repolist provides clean check-update',
    'yum': 'install update remove search info list history repolist provides clean',
    'zypper': 'refresh update install remove search dist-upgrade info repos',
    'apk': 'add del update upgrade search info',
    'snap': 'install remove list refresh find info',
    'flatpak': 'install update uninstall list run search remote-add info',
    'ip': 'addr a link route r neigh rule netns',
    'kubectl': 'get describe logs apply exec delete rollout port-forward scale config edit create top cp',
    'npm': 'install run start test update uninstall init ci publish audit outdated list exec',
    'pip': 'install uninstall list freeze show download',
    'pip3': 'install uninstall list freeze show download',
    'cargo': 'build run test check add update clippy fmt install new clean doc publish',
    'gh': 'pr repo issue run release workflow auth api secret browse gist status',
    'adb': 'devices shell install push pull logcat connect disconnect pair reboot uninstall tcpip root remount sideload '
           'forward reverse kill-server start-server',
    'tmux': 'attach new ls kill-session new-session kill-server list-sessions',
    'zfs': 'list create destroy snapshot rollback send receive set get mount unmount',
    'zpool': 'status list scrub import export create add replace iostat clear history trim upgrade',
    'qm': 'list start stop shutdown reboot status config set create destroy clone migrate snapshot rollback resize importdisk '
          'monitor terminal unlock',
    'pct': 'list start stop shutdown reboot status enter exec config set create destroy clone migrate snapshot rollback push pull '
           'resize unlock',
    'rc-service': 'restart start stop status reload zap', 'service': 'restart start stop status reload',
    'emerge': '@world @system @preserved-rebuild @live-rebuild', 'rc-update': 'add del show update',
    'eselect': 'news kernel profile python repository editor locale',
    'equery': 'belongs files depends uses list size which check hasuse',
    'emaint': 'sync all',
    'ollama': 'list run pull ps show rm serve stop create cp push',
    'ufw': 'status enable disable allow deny delete reload',
    'btrfs': 'subvolume filesystem scrub balance device check',
    'wg': 'show set genkey pubkey showconf', 'wg-quick': 'up down save',
    'nmcli': 'device connection general radio networking monitor',
    'pm': 'list install uninstall path clear grant revoke disable-user enable',
    'am': 'start force-stop broadcast kill startservice',
    'winget': 'install upgrade search list uninstall show export import source',
    'choco': 'install upgrade list uninstall search info outdated',
    'scoop': 'install update search list uninstall status bucket info',
    'brew': 'install update upgrade list search uninstall info cleanup doctor services tap outdated',
}

# In the pages these are for every system, or missing. A Windows shell has only what's in this list.
ON_WINDOWS = """
git docker docker-compose kubectl helm npm node npx yarn pnpm python pip ssh scp sftp ssh-keygen ssh-add curl tar ping code
dotnet go cargo rustc rustup java javac mvn gradle gh glab az aws gcloud terraform vagrant ffmpeg ffprobe yt-dlp adb fastboot
vim nvim nano ruby gem perl php composer hugo make cmake 7z sqlite3 mysql psql redis-cli podman minikube ollama nvidia-smi
whoami hostname nslookup netstat arp route tracert ipconfig exit echo cd dir type more sort find rclone restic wsl ssh-copy-id
magick deno bun uv pipx poetry jq rg fd fzf bat lazygit telnet ftp
""".split()
# toybox and toolbox, what `adb shell` has
ON_ANDROID = """
ls cd cat cp mv rm mkdir rmdir grep echo exit clear tail head top df du ps kill killall chmod chown chgrp find tar gzip gunzip
zcat ping ping6 ip ifconfig netstat nc ss su id whoami uname uptime free mount umount dd sed sort uniq wc diff cmp xargs watch tee
which date cal sleep seq cut tr paste printf touch ln stat file readlink realpath basename dirname mktemp md5sum sha1sum sha256sum
base64 xxd od strings split expr env export set unset alias pwd test true false time timeout nohup nice renice ionice pgrep pkill
pidof lsof lsmod lsusb lspci lsblk blkid dmesg modprobe insmod rmmod sync reboot chroot chcon getenforce setenforce
restorecon truncate tac rev nl fold comm cpio patch traceroute traceroute6 iotop vmstat iw rfkill ulimit setsid sh vi bc hostname
""".split()
# what the pages don't have as a command of its own: " "-separated, l m w a in front
EXTRA = {
    'am': 'a', 'pm': 'a', 'cmd': 'a', 'svc': 'a', 'content': 'a', 'setprop': 'a', 'ime': 'a', 'appops': 'a', 'dpm': 'a',
    'uiautomator': 'a', 'run-as': 'a', 'start': 'aw', 'stop': 'a', 'device_config': 'a', 'logcat': 'a', 'toybox': 'a',
    'getenforce': 'al', 'setenforce': 'al', 'restorecon': 'al', 'chcon': 'al', 'ping6': 'al', 'traceroute6': 'al',
    'emerge': 'l', 'qlist': 'l', 'qfile': 'l', 'dispatch-conf': 'l', 'etc-update': 'l', 'env-update': 'l', 'eclean': 'l',
    'eclean-dist': 'l', 'revdep-rebuild': 'l', 'perl-cleaner': 'l', 'ebuild': 'l', 'pkgdev': 'l', 'pkgcheck': 'l',
    'genkernel': 'l', 'openrc': 'l', 'rc-status': 'l', 'pveversion': 'l', 'vzdump': 'l', 'pvesh': 'l', 'fg': 'lma', 'bg': 'lma',
    'jobs': 'lma', 'unzip': 'lma', 'export': 'lma', 'source': 'lm', 'cls': 'w', 'ipconfig': 'w', 'tracert': 'w', 'copy': 'w',
    'move': 'w', 'del': 'w', 'ren': 'w', 'tasklist': 'w', 'taskkill': 'w', 'systeminfo': 'w', 'sfc': 'w', 'chkdsk': 'w',
    'diskpart': 'w', 'robocopy': 'w', 'xcopy': 'w', 'shutdown': 'lmw', 'powershell': 'w', 'pwsh': 'lmw', 'winget': 'w',
}
EVERYDAY_WINDOWS = """
cd dir cls git winget ping ipconfig ssh curl docker npm python pip code type copy move del mkdir rmdir exit echo choco scoop
wsl powershell tasklist taskkill netstat tracert nslookup systeminfo sfc chkdsk shutdown Get-ChildItem Set-Location
Get-Content Copy-Item Remove-Item Move-Item New-Item Get-Process Stop-Process Get-Service Restart-Service Start-Service
Stop-Service Get-Help Get-Command Select-String Invoke-WebRequest Test-NetConnection robocopy xcopy
""".split()
# the command that follows is the real one
WRAPPERS = {'sudo', 'doas', 'env', 'nohup', 'time', 'watch', 'xargs', 'exec', 'nice', 'ionice', 'strace', 'command', 'builtin',
            'timeout', 'setsid', 'chroot', 'su', 'then', 'do', 'else', 'adb shell'}
# what follows is never a subcommand
PLAIN = set('echo mc make man which type whereis whatis tldr help kill killall pkill pgrep grep cd ls cat printf ssh scp mosh trap '
            'test alias unset export source read tmux-ls apropos less more nano vim vi top htop'.split())
NAME = re.compile(r'[A-Za-z0-9][A-Za-z0-9_.+-]*$')
SUB = re.compile(r'[a-z][a-z0-9_-]*$')
OPTION = re.compile(r'--?[A-Za-z0-9][A-Za-z0-9_-]*=?$')
SYSTEMS = {'common': 'lm', 'linux': 'l', 'osx': 'm', 'windows': 'w', 'android': 'a'}


class Node:
    def __init__(self):
        self.systems = set()
        self.alias = False
        self.page = False
        self.options = []
        self.children = collections.OrderedDict()

    def child(self, name, systems):
        c = self.children.setdefault(name, Node())
        c.systems |= set(systems)
        return c

    def add(self, option):
        if option not in self.options and len(option) < 28:
            self.options.append(option)


def alternatives(text):
    """{{[-l|--long]}} -> -l, --long; {{[i|install]}} -> install; {{start|stop}} -> start, stop; else nothing"""
    t = text.strip()
    same = t.startswith('[') and t.endswith(']')
    if same:
        t = t[1:-1]
    if '|' not in t:
        return []
    a = [x.strip() for x in t.split('|')]
    if same and not any(x.startswith('-') for x in a):
        return max(a, key=len)
    return a


def tokens(line):
    """Words, options, and lists of alternatives; None for what you'd fill in yourself."""
    for m in re.finditer(r'((?:\{\{.*?\}\}|[^\s{]|\{(?!\{))+)', line):
        t = m.group(1)
        if t.startswith('{{') and t.find('}}') == len(t) - 2:
            yield alternatives(t[2:-2]) or None
        elif '{{' in t:
            head = t[:t.index('{{')]
            a = alternatives(t[2:t.index('}}')]) if t.startswith('{{') else None
            yield a if a else head if OPTION.match(head) else None
        else:
            yield t


def read_examples(root, systems, line, chain):
    """One example: what follows the command of this page."""
    for part in re.split(r'\s(?:\|\||\||&&|;|>|>>|<)\s', line):
        t = list(tokens(part))
        while t and isinstance(t[0], str) and (t[0] in WRAPPERS or '=' in t[0]) and t[0] != chain[0]:
            t.pop(0)
            while t and isinstance(t[0], str) and t[0].startswith('-'):
                t.pop(0)
        if not t or t[0] != chain[0]:
            continue
        node, args, after_option, depth = root.children.get(t[0]), False, False, 0
        if node is None:
            continue
        for x in t[1:]:
            if x is None:
                args = True
                continue
            options = [o for o in (x if isinstance(x, list) else [x]) for o in o.split() if OPTION.match(o)]
            if options:
                for o in options:
                    node.add(o)
                after_option = True
                continue
            words = [w for w in (x if isinstance(x, list) else [x]) if SUB.match(w) and len(w) > 1]
            if args or not words or t[0] in WRAPPERS:
                args = True
                continue
            if isinstance(x, str) and x in node.children:
                node, depth = node.children[x], depth + 1
            elif after_option or t[0] in PLAIN or (isinstance(x, list) and (depth > 0 or len(words) < len(
                    [w for w in x if w != '...']))):
                args = True  # may be the value of that option, or anything else
            elif isinstance(x, list):
                for w in words:
                    node.child(w, systems)
                args = True
            else:
                node, depth = node.child(words[0], systems), depth + 1


def main(tldr, out):
    root = Node()
    translated = collections.Counter()
    for d in os.listdir(tldr):
        if d.startswith('pages.'):
            for p in os.listdir(os.path.join(tldr, d)):
                q = os.path.join(tldr, d, p)
                if os.path.isdir(q):
                    translated.update(f[:-3] for f in os.listdir(q))
    pages = []
    for platform, systems in SYSTEMS.items():
        folder = os.path.join(tldr, 'pages', platform)
        for f in sorted(os.listdir(folder)):
            text = open(os.path.join(folder, f), encoding='utf-8').read()
            title = text.split('\n', 1)[0].lstrip('# ').strip().replace('\\', '')
            words = title.split()
            if not words or not NAME.match(words[0]) or len(words[0]) < 2:
                continue
            node, chain = root, []
            for w in words:
                if OPTION.match(w):
                    node.add(w)
                    break
                if chain and not SUB.match(w):
                    break
                node = node.child(w, systems)
                chain.append(w)
            node.page = True
            node.alias |= 'is an alias of' in text
            pages.append((platform, systems, text, chain, f[:-3]))
    root.children['mc'].children.clear()  # Midnight Commander, not the other mc
    for name, systems in EXTRA.items():
        root.child(name, systems)
    for _, systems, text, chain, _ in pages:
        for line in re.findall(r'^`(.+)`$', text, re.M):
            read_examples(root, systems, line, chain)
    for chain, subs in FIRST.items():
        node = root
        for w in chain.split():
            node = node.child(w, node.systems if node is not root else '')
        for s in subs.split():
            node.child(s, node.systems)
    for names, system in ((ON_WINDOWS, 'w'), (ON_ANDROID, 'a')):
        for n in names:
            c = root.child(n, system)

            def spread(x):
                x.systems.add(system)
                for y in x.children.values():
                    spread(y)
            spread(c)
    of_page = {' '.join(chain): f for _, _, _, chain, f in pages}

    def rank(name, node):
        best = 0
        for i, w in enumerate(EVERYDAY):
            if w == name:
                best = 100 - i * 60 // len(EVERYDAY)
        if name in EVERYDAY_WINDOWS and node.systems == {'w'}:
            best = 100 - EVERYDAY_WINDOWS.index(name)
        if best:
            return best
        if node.alias or not node.page:
            return 10
        return 12 + min(20, translated[of_page.get(name, '')]) + min(6, len(node.children))

    lines = []

    def write(name, node, depth, first):
        systems = ''.join(s for s in 'lmwa' if s in node.systems)
        if not systems:
            return
        fields = [' ' * depth + name, systems] + ([str(rank(name, node))] if depth == 0 else []) + [' '.join(node.options)]
        lines.append('\t'.join(fields).rstrip('\t '))
        order = FIRST.get(first, '').split()
        # sorting keeps the order of the pages among the rest
        for k in sorted(node.children, key=lambda k: (order.index(k) if k in order else len(order), node.children[k].alias)):
            write(k, node.children[k], depth + 1, first + ' ' + k)

    for name in sorted(root.children, key=lambda n: (n.lower(), n)):
        write(name, root.children[name], 0, name)
    with open(out, 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines) + '\n')
    print(len([x for x in lines if x[0] != ' ']), 'commands,', len(lines), 'lines,', os.path.getsize(out), 'bytes')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
