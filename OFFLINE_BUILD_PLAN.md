# Offlineplan för UnApp2

## Målet

UnApp2 ska kunna skapa och bygga riktiga, fristående Android-APK:er direkt på telefonen. GitHub Actions och externa byggservrar ska inte behövas i appens användarflöde.

Måltelefon: Samsung Galaxy S22 Ultra, ARM64, Android 16.

## Nuläge (kontrollerat 2026-11-29)

- Lokal AI finns redan via llama.cpp och Qwen3 1.7B GGUF.
- Modellen hämtas första gången och kör därefter lokalt. Modellfilen är cirka 1,45 GB.
- AppForge skapar i nuläget ett Kotlin/Jetpack Compose-projekt och kan exportera det som ZIP.
- APK-bygget för genererade projekt sker fortfarande via GitHub Actions.
- Den befintliga GitHub-baserade byggvägen ska inte tas bort förrän en lokal byggväg är implementerad och testad.

## Vald teknisk riktning

Bygg en inbyggd ARM64-byggmotor med en lokal pipeline motsvarande:

1. AAPT2: kompilera och länka manifest/resurser.
2. Java-kompilator: kompilera appens Java-källkod mot en lokalt installerad Android-plattform.
3. D8/R8: konvertera bytekod till DEX.
4. APK-packning: skapa APK med rätt filstruktur och okomprimerad resources.arsc.
5. apksig: signera APK lokalt.
6. Android PackageInstaller: erbjuda installation av den färdiga APK-filen.

Den öppna AIDE-OS-implementationen har dokumenterat att en sådan pipeline kan köras på Android utan root eller Linux-userland. Den är GPL-3.0-or-later, så dess kod får inte kopieras in utan att UnApp2:s licens- och källkodsåtaganden hanteras. I första hand används dess offentligt dokumenterade tekniska erfarenheter; eventuell kodåteranvändning kräver separat licenshantering.

## Viktiga produktbeslut

- AI-modellen och byggverktygen får hämtas en gång och lagras i appens privata lagring.
- Efter att installationen är klar ska generering, kompilering, signering och APK-export fungera i flygplansläge.
- För helt offline-första-start måste modell och verktyg levereras förinstallerade; det ger en mycket stor installationsfil. Standardalternativet är därför engångsnedladdning följt av helt offline-drift.
- Första lokala byggversionen ska stödja en tydligt avgränsad uppsättning funktioner och inga externa Gradle-/Maven-beroenden. Funktioner ska bara marknadsföras som stödda när de faktiskt genereras och testas.
- Den befintliga ZIP-exporten behålls som reserv och för utvecklare.
- GitHub-kopplingen blir överflödig först när lokal APK-byggning passerar tester på den faktiska måltelefonen.

## Genomförandesteg

### Steg 1 – Förbered genererade projekt för offlinebygge
- Definiera ett litet, versionshanterat appformat.
- Minska beroendet av externa Maven-artefakter i första offlineprofilen.
- Behåll projektdata och användarens beskrivning lokalt.

### Steg 2 – Lägg till ARM64-byggverktyg
- Lägg till AAPT2 som kan köras på Android ARM64.
- Lägg till Java-kompilator, D8 och apksig som körs på Android Runtime.
- Installera och verifiera Android-plattformens android.jar lokalt.
- Verifiera licenser, SHA-256 och tillräckligt lagringsutrymme för varje verktyg.

### Steg 3 – Implementera LocalApkBuilder
- Kör varje byggsteg i arbetsbakgrund med tydliga statusmeddelanden.
- Avbryt säkert, behåll bygglogg och rensa temporära filer.
- Skapa och signera APK lokalt.
- Kontrollera APK-signatur och filstorlek innan export.

### Steg 4 – Integrera i AppForge
- Ersätt molnknappen med **Bygg APK på telefonen**.
- Visa om AI-modell och byggverktyg är installerade.
- Spara APK via Androids filväljare.
- Ta bort GitHub-token och molnbyggaren när lokal byggning är verifierad.

### Steg 5 – Verifiera på Galaxy S22 Ultra
- Bygg och installera en enkel app.
- Bygg miniräknare och kontrollera beräkningar.
- Testa flygplansläge efter engångsinstallation av modell och verktyg.
- Kontrollera minne, temperatur, lagring och byggtid.

## Acceptanskriterier

- Inget GitHub-konto, PAT, nätverk eller byggserver krävs för att skapa och bygga en APK efter engångsinstallation.
- APK:n är en fristående Android-app med eget paketnamn och signatur.
- APK:n kan sparas och installeras på Galaxy S22 Ultra.
- AppForge rapporterar tydligt fel i stället för att visa falskt byggresultat.
- Alla påstådda offlinefunktioner har testats med nätverket avstängt.

## Aktuell status

Planen är beslutad. Den lokala AI:n finns redan. Lokal APK-kompilering är ännu inte integrerad; GitHub Actions är tills vidare endast den nuvarande byggvägen för utvecklingsversionen av UnApp2.
