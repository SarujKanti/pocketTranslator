# Turning on Google (Gmail) sign-in

The app builds and runs without this; sign-in says "coming soon" until `app/google-services.json` exists.

## Before releasing it: Google Play's rules for children's apps
- The key of the test builds (`app/preview-debug.keystore`) is in this public repository, so remove
  its two fingerprints from Firebase before releasing.
- Aimed only at children: do not use Google Sign-In.
  <https://developers.google.com/terms/api-services-user-data-policy>
- Aimed at children and grown-ups: sign-in must be optional and the whole app must work without it.
  The app does not meet this yet: spending coins asks for sign-in.
  <https://support.google.com/googleplay/android-developer/answer/9893335>
- Apps with accounts need "delete account" in the app and on a web page. The app has neither yet.
  <https://support.google.com/googleplay/android-developer/answer/13327111>

## Firebase (console.firebase.google.com)
1. Create a project (Google Analytics off).
2. Add one Android app: `com.saruj.dictionary`.
3. Project settings > General > Your apps > Add fingerprint, all on that one app:
   - test builds, SHA-1: `57:C2:9E:AB:FA:CD:2D:B9:16:81:13:9C:96:8A:B3:D9:C0:A0:B6:49`
   - test builds, SHA-256: `DD:CD:3B:6D:A9:EC:CB:63:60:06:BE:CC:5F:03:F8:E4:D0:95:4A:37:66:4E:13:7F:61:D0:92:F4:0C:F4:C2:85`
   - Play Store: SHA-1 and SHA-256 of **both** the app signing key and the upload key
     (Play Console > App integrity > Play app signing). Without the app signing key,
     sign-in fails for people who install from Play.
4. Authentication > Sign-in method > Google > Enable; set the public name and support email; Save.
5. Firestore Database > Create (production mode) > Rules: paste `firestore.rules` > Publish.
   If the project already serves other apps, do not replace their rules: add only the `users` block.
6. Download `google-services.json` (after steps 3 and 4) into `app/`.

## Google Auth Platform (console.cloud.google.com/auth, same project)
- Branding: app name, support email, home page, privacy policy, developer contact.
- Audience: External, then Publish app (In production).

## Play Console
- New version code.
- Privacy policy link, Data safety form (name, email address, user ID; deletion link), Target audience.
- Release to Internal testing first, install from Play and sign in, then release to everyone.

Each signed-in person appears under Authentication > Users, with a `users/<id>` record in Firestore.

# The daily question bank (no sign-in)

The app fetches new questions from Firestore at most once a day and keeps them on the phone. Only
questions come down; nothing about the child goes up. Without the Firebase file the app uses the
questions inside it, and a child never gets the same question again until a bank is used up
(remembered on the phone).

1. Firestore Database > Rules: add the `questionBank` block from `firestore.rules` > Publish.
2. Firestore Database > Data > Start collection `questionBank`. One document per bank, its ID made
   of language, subject and level, for example `en_quiz_nursery`, `en_quiz_lkg`, `en_quiz_ukg`.
   Each document has one field `rows` (an array of strings), each string one question written like
   the app's own quiz files: `question | picture | right answer | wrong answer | wrong answer`.
3. For the preview builds to fetch them: Project settings > Your apps > Add app > Android, package
   `com.saruj.dictionary.preview`, add the test builds' SHA-1 above, then download the new
   `google-services.json` (it lists both apps) and save its whole text in GitHub:
   pocketTranslator > Settings > Secrets and variables > Actions > New repository secret, name
   `GOOGLE_SERVICES_JSON`. The next preview build picks it up.
