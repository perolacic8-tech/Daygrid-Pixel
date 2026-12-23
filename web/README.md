# Daygrid

A web app for the day, food and grades. It runs in the browser and can be installed on Windows and on phones.
It has no build step and no server of its own. Opened on its own, everything a person enters stays in their browser.
Opened inside Claude, it also shares the entries between that person's devices, where nobody else can read them,
the text in the bar on Today goes to Claude, which sorts it,
and a question on the notes page goes to Claude together with the notes and recent entries.

- `index.html`, `style.css`: the page and its look
- `js/app.js`: clicks and forms, `js/views.js`: the pages, `js/forms.js`: dialogs
- `js/theme.js`: the colors to choose from. A new color in `style.css` is written as `rgb(var(--c-170c2b, 23 12 43))` and added to its list
- `js/ai.js`: asks Claude where a note belongs. Only works when the app runs inside Claude
- `js/sentence.js`: sorts notes with fixed rules when Claude is not there, `js/food.js`: food values and energy need, `js/grades.js`: points
- `js/live.js`: NBA teams and games from ESPN. Inside Claude it reads `nba.json`, made with `npm run nba`
- `js/store.js`: saving, undo and sample data
- `js/sync.js`: the same entries on all devices, `js/merge.js`: which version of an entry counts. Only inside Claude
- `js/install.js`: the button that installs the app from the Claude desktop app
- `js/notes.js`: the notes page, `js/notetext.js`: notes as text for searching and for Claude
- `js/vendor/editor.js`: the text editor Tiptap in one file, made from `scripts/editor.js` with `npm install` and `npm run editor`
- `sw.js`: offline use. A new file has to be added to its list.

Start it with `npm start` and open http://localhost:8080. Check the calculations with `npm test`.
The food values are typical averages, not those of a certain product.
