"""Vrai essai : Koalahub met a jour deux applis sur un telephone virtuel. Compte les demandes d'Android."""
import re, subprocess, time, os
os.makedirs('rapport', exist_ok=True)
J=open('rapport/journal.txt','w')
def log(*a):
    t=' '.join(map(str,a)); print(t, flush=True); J.write(t+'\n'); J.flush()
def sh(c, t=120):
    r=subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=t); return r.stdout+r.stderr
def adb(*a): r=subprocess.run(['adb',*a],capture_output=True,text=True); return (r.stdout+r.stderr).strip()
n=0
def photo(nom):
    global n; n+=1
    open(f'rapport/{n:02d}-{nom}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def noeuds():
    sh('rm -f /sdcard/u.xml'); sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml'); r=[]
    for m in re.finditer(r'<node [^>]*>',x):
        g=lambda k:(re.search(k+r'="([^"]*)"',m[0]) or ['',''])[1]
        b=list(map(int,re.findall(r'\d+',g('bounds')))) or [0,0,0,0]
        r.append((g('text'),g('content-desc'),g('package'),((b[0]+b[2])//2,(b[1]+b[3])//2)))
    return r
def touche(*textes, paquet=None):
    for t,d,p,(x,y) in noeuds():
        if (t in textes or d in textes) and (paquet is None or paquet in p): sh(f'input tap {x} {y}'); return t or d
def version(p): return (re.search(r'versionName=(\S+)',sh(f'dumpsys package {p}')) or [0,'absente'])[1]
def source(p): return (re.search(r'installerPackageName=(\S+)',sh(f'dumpsys package {p}')) or [0,'?'])[1]
H='com.koala.hub'; A='com.koala.ants'; B='com.koala.air'
def etat(): log('  Koalants',version(A),'('+source(A)+')','| Koalair',version(B),'('+source(B)+')')
def tour(nom, attendues):
    for _ in range(10):
        if not touche('Wait','Close app'): break
        log('  telephone virtuel fige, on attend'); time.sleep(8)
    sh(f'am force-stop {H}'); sh(f'am start -n {H}/.MainActivity'); time.sleep(6)
    for _ in range(15):
        if any(t in('Tout installer','Installer') for t,*_ in noeuds()): break
        time.sleep(3)
    time.sleep(2); photo(nom+'-accueil')
    log(nom,': touche',touche('Tout installer','Installer')); dem=0; fin=time.time()+150
    while time.time()<fin:
        time.sleep(2); touche('Wait'); ns=noeuds(); tx=[a for a,*_ in ns]
        if any('packageinstaller' in p for _,_,p,_ in ns):
            photo(nom+'-demande'); b=touche('Update','Install','UPDATE','INSTALL','Update anyway','Done','DONE',paquet='packageinstaller')
            if b and b.upper()=='DONE': log('  ecran de fin, touche',b); time.sleep(2)
            elif b: dem+=1; log('  demande Android, touche',b); time.sleep(4)
            else: log('  ecran Android sans bouton connu',[t for t in tx if t])
        elif any(t in ("C'est à jour","Terminé","C&apos;est à jour","C&#39;est à jour") for t in tx): break
    photo(nom+'-fin'); log('  textes :',[t for t in tx if t][:14]); log('  demandes :',dem,'attendues :',attendues); etat(); return dem
log('Android',sh('getprop ro.build.version.release').strip())
log('hub',adb('install','-r','hub.apk')); log('ants (telephone)',adb('install','ants.apk')); log('air (telephone)',adb('install','air.apk'))
sh(f'appops set {H} REQUEST_INSTALL_PACKAGES allow'); sh(f'pm grant {H} android.permission.POST_NOTIFICATIONS'); etat()
tour('1-premiere-fois',2)
log('Remise des anciennes versions, comme si Koalahub les avait installees')
log(sh(f'pm uninstall {A}').strip(), sh(f'pm uninstall {B}').strip())
log(adb('install','-i',H,'ants.apk')); log(adb('install','-i',H,'air.apk')); etat()
tour('2-fois-suivantes',0)
log('Installateur du telephone (secours), comme sur un telephone qui refuse la methode silencieuse')
log(sh(f'pm uninstall {A}').strip(), sh(f'pm uninstall {B}').strip())
log(adb('install','ants.apk')); log(adb('install','air.apk')); sh(f'am force-stop {H}')
log(adb('root')); time.sleep(5); adb('wait-for-device'); time.sleep(20); P=f'/data/data/{H}/shared_prefs/hub.xml'
sh(f"sed -i 's#</map>#<boolean name=\"classique\" value=\"true\" /></map>#' {P}"); log('  reglage pose :','classique' in sh(f'cat {P}')); etat()
tour('2b-secours',2)
sh(f"sed -i 's#<boolean name=\"classique\" value=\"true\" />##' {P}")
log('Appli absente : installation depuis la grille')
sh(f'am force-stop {H}'); sh(f'am start -n {H}/.MainActivity'); time.sleep(8)
log('touche',touche('Installer Koalapage')); time.sleep(2); photo('3-absente'); log('touche',touche('Installer'))
for _ in range(20):
    time.sleep(2); b=touche('Install','INSTALL',paquet='packageinstaller')
    if b: log('  demande Android, touche',b)
    if version('com.koala.page')!='absente': break
time.sleep(2); photo('3-absente-fin'); log('  Koalapage',version('com.koala.page'))
time.sleep(2); touche('Fermer'); time.sleep(2); log('ouverture',touche('Ouvrir Koalants')); time.sleep(4); photo('4-ouverture')
log('  ecran :',re.findall(r'topResumedActivity=.*',sh('dumpsys activity activities'))[:1])
log('erreurs :',sh('logcat -d -s Koalahub:E')[-6000:].strip() or 'aucune')
log('Appli ajoutee au catalogue, verification faite il y a un instant')
subprocess.run(['adb','root']); time.sleep(4); sh(f'am force-stop {H}')
X=f'/data/data/{H}/shared_prefs/hub.xml'; sh(f"sed -i '/_koalazap/d' {X}"); log('  version connue apres effacement :', 'koalazap' in sh(f'cat {X}'))
sh(f'am start -n {H}/.MainActivity'); time.sleep(1.5); log('touche',touche('Installer Koalazap')); time.sleep(7); photo('5-nouvelle'); log('  textes :',[t for t,*_ in noeuds() if t][:8])
log('plantages :',sh('logcat -d -b crash')[-3000:].strip() or 'aucun')
