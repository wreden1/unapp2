# UnApp2 – AI-appbyggare för Android

UnApp2 är nu renodlat till en enda huvudfunktion: att hjälpa användaren skapa Android-appar med lokal AI.

## Det som finns kvar
- Native Android-app byggd med Kotlin och Jetpack Compose.
- AppForge som enda huvudgränssnitt.
- Beskrivning av appidé, tillåtna behörigheter samt egna tillåtna/förbjudna regler.
- Lokal Qwen-modell via llama.cpp efter att modellen laddats ner.
- Lokal lagring av appprojekt och appspecifikationer.
- Förhandsvisning av AI:ns appspecifikation.
- GitHub Actions-workflow för att bygga UnApp2:s egen test-APK.

## Borttaget
- Character Studio och karaktärschatt.
- Fristående bildgenerering och dess modellnedladdare.
- Bildgenereringens dokumentation och separata byggworkflow.
- Den gamla startsidan med allmän chatt, sparade idéer och övriga funktionskort.

## Viktig aktuell begränsning
AppForge skapar i nuläget en detaljerad appspecifikation och en visuell förhandsvisning av planen. Den genererar ännu inte ett komplett Android Studio-projekt med körbar källkod och kan ännu inte kompilera en separat APK för varje app som användaren beskriver. Det är nästa stora utvecklingssteg.

## Lokal AI
AI-modellen laddas ner första gången och körs därefter lokalt på enheten. Första nedladdningen kräver internet. Appens AI-inferens är avsedd att fungera offline efter nedladdningen.

## Bygg UnApp2:s test-APK
Öppna GitHub-repositoryt och gå till **Actions**. Kör workflowen **Build UnApp APK**. När bygget lyckas laddar du ner artefakten **UnApp-debug-apk** och installerar APK-filen på Android.

Detta bygger själva UnApp2-appen. Det bygger inte automatiskt de appar som användaren beskriver i AppForge.
