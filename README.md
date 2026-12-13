# TrustNote

Titkosított, offline jegyzet-app Androidra. Szöveg és képek, amelyekhez csak te férsz hozzá
**PIN-kóddal, jelszóval vagy ujjlenyomattal**.

## Funkciók

- Jegyzetek címmel, szöveggel, kitűzéssel, kereséssel
- Képek hozzáadása a galériából (a rendszer képválasztójával, tárhely-engedély nélkül), nagyítható nézet
- Feloldás PIN-kóddal **vagy** jelszóval, opcionálisan ujjlenyomattal
- Azonnali zárolás, ha az app háttérbe kerül vagy kikapcsol a képernyő
- PIN/jelszó csere, ujjlenyomat be/ki, önmegsemmisítés, teljes törlés

## Biztonsági modell

| Védelem | Megvalósítás |
|---|---|
| Titkosítás | AES-256-GCM (hitelesített) – minden jegyzet és kép külön fájl, saját véletlen IV-vel; a fájlazonosító AAD-ként bele van kötve |
| Kulcs | Véletlen 256 bites mesterkulcs. Tárolva: `Keystore_eszközkulcs( AES-GCM( PBKDF2-SHA256(PIN/jelszó, só, 150 000 kör), mesterkulcs ) )` |
| Eszközhöz kötés | Az Android Keystore (TEE / StrongBox, ha van) nem exportálható kulcsa – a fájlok egy másik eszközre másolva visszafejthetetlenek, offline brute-force nem lehetséges |
| Ujjlenyomat | Külön Keystore-kulcs `BIOMETRIC_STRONG` hitelesítéshez kötve; új ujjlenyomat felvételekor a hardver véglegesen érvényteleníti |
| Hálózat | Nincs `INTERNET` engedély (a függőségekből is kiszedve) → az Android kernel szinten tiltja a hálózati socketet |
| Mentés | `allowBackup=false`, adatkinyerési szabályok mindent kizárnak → nincs felhőmentés, nincs eszközátvitel, nincs `adb backup` |
| Képernyő | `FLAG_SECURE` → nincs képernyőkép, képernyőfelvétel, „legutóbbi appok” előnézet |
| Billentyűzet | Jegyzetmezők: `IME_FLAG_NO_PERSONALIZED_LEARNING` (inkognitó); jelszómezők: jelszó-billentyűzet |
| Képek | Újrakódolás importáláskor → minden EXIF metaadat (GPS, eszköz, dátum) törlődik. Nyílt kép sosem kerül lemezre |
| Brute-force | 5 hiba után 30 mp, majd duplázódó várakozás (max. 1 óra); opcionális önmegsemmisítés 10 hiba után |
| Memória | Zároláskor a mesterkulcs nullázódik, a visszafejtett tartalom és a képgyorsítótár törlődik |

### Őszinte korlátok

- **Elfelejtett PIN/jelszó = elveszett adat.** Nincs hátsó ajtó, nincs visszaállítás.
- **Az app eltávolítása vagy az adatai törlése** minden jegyzetet véglegesen töröl (szándékosan nincs mentés).
- Rootolt / kártevővel fertőzött telefonon, **nyitott** széf mellett a memória olvasható – ez ellen egyetlen app sem véd teljesen.
- 4 jegyű PIN-nél az eszközön történő próbálgatás ellen a várakozási idő és az önmegsemmisítés véd; erősebb védelemhez jelszót vagy 6+ jegyű PIN-t használj.

## Build

```bash
# Android SDK (platform 35, build-tools 35) szükséges, local.properties-ben sdk.dir
./gradlew assembleRelease
```

A release aláírás a gitignore-olt `keystore.properties` + `*.jks` fájlból jön (ha nincs, debug kulccsal aláír).
**A kulcsot őrizd meg:** frissítést csak ugyanazzal a kulccsal aláírt APK-val lehet telepíteni, különben
újratelepítés kell, ami az összes jegyzetet törli.
