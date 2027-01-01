# Privacy

Klawo Keyboard doesn't collect anything and doesn't send anything anywhere. It doesn't have the
internet permission, so it couldn't even if it wanted to.

What stays on your phone, inside the keyboard's own storage:

- **Personal dictionary**: words you added yourself with "+ Add"
- **Favourite words**: how often you used words the keyboard already knows, one list per language.
  Just the word and a number. No sentences, no order, no times, no apps. You can switch this off or
  delete it in Settings → Preferences ("Learn my favourite words", "Forget my favourite words")
- With "Writing about yourself" on "Prefer not to say": how often you wrote `я зробив` and how often `я зробила` (or
  `zrobiłem` / `zrobiłam`). Two numbers in the same list, so they go with it
- Commands in terminals: how often you used which one, `git` or `git commit`, if it's in the keyboard's own list. Nothing
  else of what you type there: no names, no files, no passwords. It's a list like the favourite words, with the same switches.
  What you've typed on the current line is only kept in memory, until you press Enter or go to another app
- The apps you've switched commands on in yourself, if they look like a terminal
- Your settings
- A crash report if the keyboard crashed. Only you see it, and it's gone once you've looked at it. "Report"
  copies it and opens this project's GitHub page in your browser, where you decide what to send

- Where your taps land on a charger compared to the keys: five numbers for each kind of charger, no letters
  and no single taps. "Delete the results" in the touch test removes them. On battery, the keyboard compares your taps
  with that to notice a wireless charger that has stopped. That's one more number, and it's only kept in memory
- The touch test (Settings → Key press), if you do it: where you touched the keyboard while you typed its
  six given sentences. Nothing is written down outside of that screen, and "Delete the results" removes it

The word counts and the touch test are in the folder Android leaves out of backups and phone transfers. Other apps
can't read it, and after a restart it's encrypted until you unlock the phone for the first time.

**Export** (Settings → Preferences → Export and import) puts all of the above except the crash report
and the touch test into one file, in a place you choose, together with the model of the device it's from: on another
one, what only fits this one is left out. The file is encrypted with your password
(AES-256-GCM, the key comes from the password through PBKDF2 with 600,000 rounds of HMAC-SHA256). Without
the password it can't be opened, not by me either. The touch test has its own "Save the results as a file",
a plain text file with positions and the six sentences. Nothing else ever leaves the keyboard.

**Language files** (Settings → Languages → a language → Get smarter suggestions): your browser downloads
them from GitHub, the keyboard only opens the page and tells it which language you want. That part of
the address stays in the browser. GitHub sees that somebody downloads the file, like every website
does. It's the same file for everybody, the keyboard only takes files it knows (it compares their
SHA-256), and nothing you type is ever added to them.

What the keyboard doesn't look at:

- Password, e-mail address, web address and "no suggestions" fields, except for terminals: there it compares the line
  you're typing with its list of commands. A terminal doesn't tell keyboards when it asks for a password. So after `sudo`, `ssh` and
  the like there are no suggestions for one line and that line isn't counted
- Fields where an app asks keyboards not to learn, like private browser tabs: you get suggestions
  there but nothing is counted
- Anything while private mode is on (the button at the left of the bar): the same, everywhere, until you
  switch it off
- Words that autocorrect wrote and words you deleted or changed right away aren't counted either

The only permission is `VIBRATE`, for the key press vibration. Uninstalling the keyboard removes
everything above, except files you exported yourself.
