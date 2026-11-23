# Appel Magique

Application Android qui simule un vrai appel téléphonique : le téléphone sonne à l'heure choisie, l'écran d'appel ressemble à celui d'Android, et quand on décroche, un personnage (le Père Noël, un lutin, la Petite Souris…) discute avec les enfants en suivant le plan que tu as écrit.

Pendant l'appel :
1. le téléphone écoute l'enfant (reconnaissance vocale d'Android, en français ou en anglais) ;
2. le texte est envoyé à Claude avec la description du personnage et ton plan ;
3. la réponse est lue à voix haute (synthèse vocale d'Android, dans la même langue).

Chaque appel se fait **en français ou en anglais**, au choix.

## Ce qu'il te faut

- Un PC (Windows, Mac ou Linux) avec **Android Studio** (gratuit) : https://developer.android.com/studio
- Un téléphone Android 8.0 ou plus récent, et son câble USB.
- Une **clé API Claude** (voir plus bas). L'appli fonctionne à l'usage : chaque appel de quelques minutes coûte quelques centimes.

## 1. Construire l'appli (l'APK)

1. Décompresse `appel-simule.zip`.
2. Ouvre Android Studio, puis **File > Open** et choisis le dossier `appel-simule`.
3. Laisse Android Studio télécharger ce qu'il faut (la barre en bas indique « Gradle sync »). La première fois, ça peut prendre 5 à 10 minutes.
   - S'il propose d'installer un SDK Android manquant (Android 15 / API 35), accepte.
4. Menu **Build > Build App Bundle(s) / APK(s) > Build APK(s)**.
5. Quand c'est fini, clique sur **locate** dans la notification : le fichier est `app/build/outputs/apk/debug/app-debug.apk`.

En ligne de commande, depuis le dossier : `./gradlew assembleDebug` (Windows : `gradlew.bat assembleDebug`).

## 2. Installer sur le téléphone

**Le plus simple, directement depuis Android Studio :**
1. Sur le téléphone : **Paramètres > À propos du téléphone**, touche 7 fois **Numéro de build** pour activer le mode développeur.
2. **Paramètres > Système > Options pour les développeurs** : active **Débogage USB**.
3. Branche le téléphone, accepte l'autorisation qui s'affiche, puis clique sur le bouton ▶ (Run) d'Android Studio.

**Ou en copiant l'APK :** envoie `app-debug.apk` sur le téléphone (câble, Drive, mail…), ouvre-le, et autorise l'installation d'applications de cette source quand Android le demande.

## 3. Régler la clé API Claude

1. Crée un compte sur https://console.anthropic.com, ajoute un moyen de paiement (Billing), puis **API Keys > Create Key**.
2. Copie la clé (elle commence par `sk-ant-`).
3. Dans l'appli : roue dentée en haut à droite **> Clé API Claude**, colle-la, puis **Tester**. Le Père Noël doit répondre une phrase.

La clé est enregistrée seulement sur le téléphone, dans les données privées de l'appli. Elle n'est pas dans l'APK.

## 4. Autorisations au premier lancement

L'écran d'accueil affiche un encadré rouge tant qu'il manque quelque chose :
- **Micro** : pour entendre les enfants.
- **Notifications** : pour la sonnerie.
- **Affichage plein écran** (Android 14 et plus) : pour que l'appel s'affiche par-dessus l'écran verrouillé comme un vrai appel.
- **Alarmes exactes** (Android 12) : pour sonner à l'heure pile.

Conseil : sur certains téléphones (Xiaomi, Huawei, Oppo, Samsung), mets aussi l'appli en **batterie « Non restreinte »** dans les paramètres de l'appli, sinon l'alarme peut être retardée.

## 5. Utiliser

1. Choisis **qui appelle**, puis la **langue de l'appel** (Français ou English).
2. Écris le **plan de l'appel**, par exemple : « Le Père Noël dit aux enfants qu'il les regarde depuis le Pôle Nord et qu'il faut être sages : ranger les jouets et aller au lit sans râler. Il demande à chacun ce qu'il aime faire. »
3. Vérifie la description des **enfants** (mets leurs prénoms, c'est beaucoup plus magique).
4. Choisis **quand** puis **Programmer l'appel**, et verrouille le téléphone. Pour essayer tout de suite : « Dans 10 s » ou **Appeler maintenant**.

Pendant l'appel :
- La sonnerie utilisée est celle de ton téléphone. Si le téléphone est en silencieux ou en « Ne pas déranger », il ne sonnera pas (comme un vrai appel).
- L'écran s'éteint contre la joue, comme un vrai appel. **Haut-parleur** et **Muet** fonctionnent, les autres boutons sont là pour le décor.
- **Appui long sur le nom du personnage** : affiche (pour toi) ce que le téléphone a compris et ce que le personnage a répondu. Pratique pour régler le plan.
- Le personnage raccroche tout seul quand il a fini (au bout de 2 à 4 minutes en général). Les enfants peuvent aussi raccrocher avec le bouton rouge.

## Personnages

Trois personnages sont fournis et modifiables : Père Noël, Lutin Pomme-de-Pin, La Petite Souris. Pour chacun tu peux changer le nom affiché, la ligne sous le nom (« Mobile »), une photo, la personnalité, et la voix (choix de la voix française installée, hauteur, vitesse, bouton **Écouter la voix**).

Pour l'anglais, chaque personnage a aussi un **nom anglais** (Père Noël devient Santa Claus) et sa propre **voix anglaise**, avec les boutons **Écouter (FR)** et **Listen (EN)**. Le plan peut être écrit en français même pour un appel en anglais : le personnage parlera quand même anglais.

Pour avoir plus de voix : **Paramètres Android > Synthèse vocale > Moteur Google > Installer les données vocales**, puis **Français** et **English (United States)**.

## Modèle Claude

Par défaut : **Claude Opus 5.5** (le plus naturel), réglé en « effort bas » pour répondre vite. Si la réponse met trop de temps à arriver pendant l'appel, choisis **Claude Sonnet 5.5** ou **Claude Haiku 5.5** dans les réglages. Si Claude refuse une demande, l'appli bascule automatiquement sur un autre modèle.

## Limites connues de cette première version

- Un seul appel programmé à la fois.
- Une seule langue par appel : le personnage ne passe pas du français à l'anglais en cours d'appel.
- L'anglais est en anglais américain (en-US).
- Il faut Internet pendant l'appel (Claude, et la reconnaissance vocale sur la plupart des téléphones).
- Le temps de réponse est de 2 à 4 secondes entre deux répliques.
- Sur certains téléphones, la reconnaissance vocale fait un petit « bip » quand elle commence à écouter.
- La reconnaissance vocale comprend mal les tout-petits : le personnage est réglé pour deviner et continuer sans faire répéter.

## Organisation du code

```
app/src/main/java/fr/appelsimule/
  MainActivity.kt            écran principal
  data/Models.kt             personnages et plan d'appel
  data/Storage.kt            sauvegarde (clé API, personnages, appel prévu)
  llm/PromptBuilder.kt       consignes données à Claude (ton, plan, fin d'appel)
  llm/ClaudeClient.kt        appel à Claude (SDK officiel Anthropic)
  call/AlarmScheduler.kt     programmation de l'alarme
  call/CallNotifier.kt       sonnerie + notification d'appel entrant
  call/IncomingCallActivity  écran d'appel par-dessus l'écran verrouillé
  call/CallScreens.kt        apparence des écrans d'appel
  call/CallSession.kt        déroulé de la conversation
  call/Voice.kt              reconnaissance vocale, synthèse vocale, écouteur/haut-parleur
  ui/                        écrans de réglage
```

Le ton du personnage se règle dans `llm/PromptBuilder.kt` : phrases courtes et mots simples, mais un vrai adulte au téléphone, pas de langage bébé.
