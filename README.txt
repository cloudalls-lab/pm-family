PM FAMILY - PHASE 1 (sign-in, lock, keys, recovery code, live encrypted test notes)

IMPORTANT: This code was NOT compiled by me. My workspace cannot download the Android
build tools. The first build may show errors. Send me the error text (not any keys).

1. Unzip this folder to a short path, for example C:\PMFamily
2. Copy YOUR google-services.json into the "app" folder:
      C:\PMFamily\app\google-services.json
   Never send this file to anyone or to me.
3. Android Studio -> Open -> choose the PMFamily folder. Wait for "Gradle sync" to finish.
   (First time it downloads a lot. Use good Wi-Fi. It can take 10-30 minutes.)
4. Firebase console -> Firestore Database -> Rules tab -> replace the rules with the
   text in firestore.rules -> Publish.
5. Firebase console -> Authentication -> Users -> Add user:
      Email    = your username + @pmfamily.example     (example: niyas@pmfamily.example)
      Password = choose one yourself (never type it in chat)
   Username in the app is only the part before the @.
6. Phone: Settings -> About phone -> tap "Build number" 7 times -> Developer options ->
   USB debugging ON. Set a screen lock (PIN/pattern/fingerprint). Plug in USB, allow.
7. Android Studio -> press the green Run button.

What to test:
- Sign in -> write recovery code on paper -> tick -> Continue -> add a test note.
- Press Home button, come back -> it asks to unlock.
- Firebase console -> Firestore -> users -> your id -> items: the note must look like
  scrambled text (not readable).
