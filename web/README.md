# Daygrid

A web app for the day, food and grades. It runs in the browser and can be installed on Windows and on phones.
It has no build step, no account and no server: everything a person enters stays in their browser.

- `index.html`, `style.css`: the page and its look
- `js/app.js`: clicks and forms, `js/views.js`: the pages, `js/forms.js`: dialogs
- `js/sentence.js`: reads "Tell me your day", `js/food.js`: food values and energy need, `js/grades.js`: points
- `js/live.js`: NBA scores from ESPN, `js/store.js`: saving and sample data
- `sw.js`: offline use. A new file has to be added to its list.

Start it with `npm start` and open http://localhost:8080. Check the calculations with `npm test`.
The food values are typical averages, not those of a certain product.
