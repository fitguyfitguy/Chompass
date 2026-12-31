# Changelog

All notable changes to Chompass are documented here.

Style: entries follow the release-text style guide (maintainer-local, not published; user-visible first, no internals). The version section is pasted verbatim onto the Codeberg release.

Contributor credits: an entry that ships someone's pull request names them as `by [@handle](https://codeberg.org/handle)`; an entry that closes their issue names the reporter as `by @handle`. The maintainer's own work (`fitguy`) carries no byline. `./scripts/changelog_credits.sh` lists the PRs closed since the last tag and flags the uncredited ones; `release:check-metadata` fails on a `pulls/N` link without a credit.

## [Unreleased]

### Added

- **Your own foods open by barcode** (Android + web): when no database knows a barcode, enter the food manually, or photograph the label on Android. The code is saved with the food, and the next scan opens it with your values, also offline. Edit any saved food to add, scan, change or remove its code. Codeberg [#237](https://codeberg.org/fitguy/Chompass/issues/237)
- **Enter a food from its label** (Android + web): in manual entry, choose Per 100 g and type the values as printed. Add the serving or package weight, then log grams, servings or packages. After a scan no database knows, Per 100 g is already selected. Codeberg [#236](https://codeberg.org/fitguy/Chompass/issues/236)

### Changed

- **Unfinished entries stay when you go back** (Android): leaving manual entry or a new recipe with Back keeps what you typed for the next time you open it. Cancel clears it.
- **When a barcode lookup fails** (Android): the scanned code is kept. Try it again with one tap, photograph the label or enter the food manually, and the code is saved with it. The messages follow your app language.
- **Undo for logged recipes** (Android): logging a saved recipe shows a confirmation with Undo.
- **Undo for caffeine, nicotine and active burn** (Android): deleting an entry shows Undo. Milk logged with a coffee comes back too.

### Fixed

- **Typed calories and macros** (Android): in manual entry, a typed number counts right away. Before, Save stayed off until you pressed Done on the keyboard, and closing the row dropped the number.
- **Changing the theme color** (Android): the new color applies in place and you stay on the screen you were on. Right after the first setup, it could open the setup again.
- **Decimals in the fiber field** (Android): typing 2.5 g of fiber in manual entry no longer turns into 25 g.
- **Amounts typed after changing the unit** (Android): editing an entry, a scan result or a favorite saves the amount and calories you see.
- **Caffeine and nicotine on another day** (Android): what you add while looking at a past day is saved to that day, not to today.
- **Calorie chart over a long time** (Android): with more than about a year of entries, the newest days no longer run off the right edge.
- **Copying meals into the next year** (Android): Copy from Day accepts days after 31 December.
- **Source day in Copy from Day** (Android): the day you copy from stays as you set it when you change the day you copy to.
- **Cut-off buttons in Add food** (Android): with trackers on, the four buttons under the search field show their full names.
- **Add another in a meal you are building** (Android): foods and recipes you tap, select, change, type in or paste go into the meal. Before, they were logged to the diary.
- **Retyping a serving weight** (Android): in manual entry, the amount stays in servings instead of switching to grams.
- **Log active burn** (Android): the sheet has side margins again, and Undo no longer covers the button.
- **Undo in Plan week** (Android): undoing the removal of an eaten meal brings it back as eaten, not as planned.
- **Tapping your current goal** (Android): choosing the goal you already have no longer resets your calorie and macro targets.
- **Restoring a sync file after a reset** (Android + web): importing a file that contains entries you deleted on this device now asks whether to restore them. Before, they stayed deleted without a message.

## [6.7.0] - 2026-12-29

### Added

- **Change a saved meal before logging** (Android + web): every saved food and recipe has a Change button. Remove an ingredient, tap a topping you used before, then log. The original stays as it is.
- **Tell AI what is different** (Android): in Change, type for example "banana instead of berries" and check the new ingredients before logging.
- **Usual foods come first** (Android + web): foods you usually log around this time lead the recent foods. On Android, variants of one meal share a row.
- **Log several foods at once** (Android): tap Select in Add Food, pick saved foods and recipes, then log them together with one Undo.
- **Combine foods into one meal** (Android): selected foods open as one meal, so you can check amounts and name before logging.
- **Turn diary entries into a recipe** (Android): select entries on Home and tap the new recipe button. The recipe opens with each entry as an ingredient, nutrients included, ready to name and save. Your diary stays as it is. Follows Codeberg [#200](https://codeberg.org/fitguy/Chompass/issues/200) by @cilgin
- **Portion buttons for photo estimates** (Android + web): set a photo result to ½, ¾, 1, 1½ or 2 portions with one tap.
- **Keep using the app during an analysis** (Android): swipe the sheet away and Home shows when the result is ready. The next analysis waits in line and starts by itself. Nothing is logged until you review it.
- **Analyze right after taking a photo** (Android): a new setting, off by default, skips the note screen for camera photos.
- **Log water from Home** (Android): the water row has a + for your usual amount. The water history can log too, and logging or deleting an amount can be undone.
- **Duplicate, copy or delete from the edit sheet** (Android): a new menu logs a copy for today, copies the entry to another day or deletes it with Undo.
- **More options when a barcode is not found** (Android): scan again, photograph the label or enter the food manually.

### Changed

- **Photos analyze without a confirmation** (Android): Analyze starts right away, with or without a note. The "Ask for a photo note" setting is gone and the note field is always visible.
- **Undo instead of a confirmation** (Android + web): deleting a weight, body fat or measurement entry or a recipe on Android, or a diary entry on the web, happens at once and can be undone.
- **Search when adding an ingredient** (Android + web): on Android it covers your foods and the databases, on the web your saved foods. Manual entry is still there.
- **Save a note without AI** (Android): changing a note keeps Save as the main button, with Correct with AI beside it.
- **Add Food says when text goes to AI** (Android): a labelled row appears while you type.

### Fixed

- **Food You import puts the right foods in your diary** (Android): with a current Food You database, most entries got the name and calories of another food, and later days stayed empty. If you already imported, import the file again: it replaces those entries, including changes you made to them. Foods now carry their brand, such as "Tofu (Brand)", and entries you deleted in Food You stay out. Recipes and quick entries are still not imported. Reported in Codeberg [#234](https://codeberg.org/fitguy/Chompass/issues/234) by @regorxxx
- **Planned meals stay planned on synced devices** (Android + web): a planned meal arrived on your other devices as eaten and counted toward their calories. It now arrives as planned, and Log now on one device logs it on the others. The web app shows such meals as Planned and can log them. Update all devices: older versions still count a synced plan as eaten. Plans that already arrived as eaten turn back into plans at the next sync, unless you edited them there.
- **Ingredients stay when saving** (web): saving an entry or logging it again from Saved Meals removed its ingredient list.
- **Ingredient edits count correctly** (Android + web): adding an ingredient to a logged recipe, or to a food without ingredients, replaced the meal's calories instead of adding to them.
- **Photos and notes are no longer lost** (Android): canceling an analysis, or starting one while another ran, dropped them. They now stay in the analysis queue. Keep in the discard dialog also keeps the note and weight.
- **Cancel stops the AI request** (Android): it kept running in the background.
- **Adding a photo to a queued analysis keeps the first one** (Android).
- **AI corrections know the ingredients** (Android + web): Reanalyze and Ask AI to correct sent only the name and amount. On Android, the ingredients are sent when no photo is used, and a photo that no longer matches the meal is left out.
- **Reanalyze opens its note field** (Android): tapping it did nothing when it was already selected.
- **Help when camera access is off** (Android): photo entry offers the gallery or the app settings, and the barcode scanner the app settings.
- **A shared photo waits for Analyze** (Android): after a canceled gallery pick, the next photo shared into the app went to the AI provider at once.
- **Turning AI off stops a running analysis** (Android): photo or text could still go to the fallback provider.
- **Unknown weights stay unknown** (web): saving an entry without a weight stored 100 g.
- **Small logging fixes** (web): barcode results use the current meal, saved meals use the current time, and recent foods and meal items show their names.

## [6.6.4] - 2026-12-29

### Changed

- **Clear Food Log also clears synced devices** (Android): with WebDAV sync set up, the next sync used to bring the cleared entries back. They now stay deleted, on your other devices too. The dialog says so.
- **GitHub Copilot is no longer supported as a custom provider** (Android + web): it only worked by presenting the app as another editor.
- **Custom calories no longer change your protein target** (Android): if you set only your own calories, or only some of the macros, the protein, carb and fat targets the app fills in can differ after this update. Protein now follows your body weight, fat keeps its minimum and carbs take up the difference (fat in keto), as in the web app. Targets where you set all three macros stay as they are.
- **Fat fills the calories when you set your own carbs** (Android + web): with fat on automatic, its target now takes up whatever protein and carbs leave open. On the web the macros could add up to well below the calorie target.

### Fixed

- **Recipes keep all their nutrients** (Android): a logged recipe kept only sugar, fiber and sodium. Vitamins, minerals, caffeine and the rest now reach the diary too, including the values you type for an ingredient by hand.
- **A sync no longer strips nutrients from recipes** (Android + web): every sync removed most vitamins and minerals from your recipe ingredients, and on Android their emoji and amounts too. Values that are already gone do not come back, and a second device still receives only macros, fiber, sugar and sodium.
- **Entries logged during a sync are kept** (Android): food logged, edited or deleted while WebDAV sync was running could be reverted.
- **Deleting a diary entry no longer deletes its favorite on synced devices** (Android + web): a starred food and its diary entry were treated as one item. Removing the favorite could delete the entry in the same way.
- **A meal or weigh-in moved to another month no longer appears twice after a sync** (Android).
- **Daily goal changes keep syncing** (Android): after the first sync, later changes to a day's goal were not sent to other devices.
- **Planned meals count only after Log now** (Android): the widget, daily summary, Progress, weight forecast, Coach, caffeine total, water goal and the Health Connect export counted planned meals as eaten, and a sync could turn a plan into an eaten meal. Past days in Progress are corrected as well.
- **An AI estimate without calories is no longer saved as 0 kcal** (Android + web): the app asks again or shows an error. Foods with a real 0, such as water, still log.
- **Home moves to the new day after midnight** (Android): with the app left open, food, water and notes went to the day before.
- **Meals can be moved into the new year** (Android): the date wheel in Edit Food stopped at 31 December. The system date picker now has the same limit as the wheel.
- **A failed weigh-in is ignored** (Android): a Bluetooth scale that reported a failed measurement could add a reading of about 328 kg.
- **Deleted scale readings stay deleted** (Android): body composition values came back with the next Health Connect import.
- **The calorie and macro bars fill once at launch** (Android): a value change during the animation restarted it from zero.
- **No reply text in release logs** (Android): a failed AI estimate wrote the start and end of the reply to the device log.
- **Macro targets no longer add up to more than the calorie target** (web): with a very low calorie target or a high carb target, protein now gives way so the fat minimum still fits.
- **Protein per kg matches the Android app** (web): the grams are rounded instead of cut off, and per kg of lean mass uses a measured lean mass when there is one.
- **Coach works with DeepSeek's own API** (Android + web): DeepSeek thinks by default and refuses follow-up requests that do not return its reasoning. The app now turns thinking off for Coach on api.deepseek.com, and for estimates unless you chose a reasoning effort.
- **The fallback provider uses its own settings** (Android): when the main provider failed, the fallback ran with the main provider's timeout, web search, reasoning effort and reply length.
- **Two servers with the same model name can back each other up** (Android): the fallback was skipped when it used the same model as the main provider, even on another server.
- **The fallback provider respects the insecure HTTP setting** (web): when the main provider failed, an estimate could go to a fallback on a plain http:// address with its API key unencrypted, even with "Allow insecure HTTP" off. The app now stops with an error.
- **Three misleading texts corrected** (Android): the empty Favorites list named the wrong swipe direction, the sync settings said food photos are never included although photo sync exists, and the English link to Nutrition Details on Home read "More ways".
- **The privacy policy lists all data sent to AI providers**: body measurements, fasting status, active calories and custom instructions were missing, and so was the water written to Health Connect.

## [6.6.3] - 2026-12-28

### Added

- **Food You history and hand-added foods import** (Android): Settings → Data gains a Food You import that reads a Food You SQLite export. Measurement rows become diary entries and hand-added products become favorites; recipes are not imported yet. Closes Codeberg [#234](https://codeberg.org/fitguy/Chompass/issues/234) by @regorxxx
- **Saved recipes can be deleted** (Android): each recipe row in Saved Meals → Recipes gains a delete button with a confirmation dialog. Follows Codeberg [#200](https://codeberg.org/fitguy/Chompass/issues/200) by @cilgin
- **Selected diary entries can be deleted at once** (Android): the selection stack gains a Delete action with undo, and Cancel no longer uses the error colour. Closes Codeberg [#230](https://codeberg.org/fitguy/Chompass/issues/230) by @LeonardoKopeski

### Fixed

- **On-device Gemma 4 E2B and E4B work again** (Android): the current model files need LiteRT-LM 0.21.0; the app's 0.16.1 runtime failed engine init on both models. Engine init failures now log the exception and show the reason in the error dialog. Closes Codeberg [#232](https://codeberg.org/fitguy/Chompass/issues/232) by @mcguiredg4878
- **Fiber is a floor, not a ceiling** (Android + web): fiber now reads as a minimum like fat, so a day over the fiber goal is no longer marked as over. Closes Codeberg [#233](https://codeberg.org/fitguy/Chompass/issues/233) by @papepopa
- **A refused AI key shows the provider's reason** (Android + web): a 401 or 403 that names a model, plan, quota, region or permission reason now shows the provider message instead of "key rejected". Pasted keys are also stripped of zero-width characters on save and load. Closes upstream [#851](https://github.com/aopv/fud-ai/issues/851).
- **CommandCode, OpenCode, ClinePass and GitHub Copilot work as custom providers** (Android + web): these OpenAI-compatible endpoints need provider-specific request headers. CommandCode and OpenCode now receive a stable per-conversation session ID, ClinePass receives its OpenAI response-format header, and GitHub Copilot receives its client headers. OpenRouter attribution and optional Eden AI / Synthorai session affinity headers are sent too.
- **Daily notes stay on the day they were written** (Android): a note saved today showed again on the next day in place of that day's own note. Notes saved before this fix move back to their own day. Closes Codeberg [#131](https://codeberg.org/fitguy/Chompass/issues/131) by @sothisismeok
- **The time fields sit below the date wheels in Log Weight and Log Body Fat** (Android): with Advanced open, the hour and minute fields were drawn on top of the date wheels. Closes Codeberg [#231](https://codeberg.org/fitguy/Chompass/issues/231) by @DontBlameMe
- **"This week" export follows the Week Starts On setting** (Android): the diary export ranged This week began on Monday whatever the week start was set to. It now begins on the day chosen under Settings → Display → Week Starts On.
- **Diary import reads short dates and times** (Android + web): a hand-edited diary file with a date like 2026-8-5 or a time like 7:05 now imports as written. Before, the app refused such a file, and the web app stored the short date as written, so the entry showed on no day.
- **Sodium from salt on a nutrition label** (Android + web): when a photographed label prints salt and no sodium, the estimate now derives sodium from the salt value. The Android label scan also leaves a nutrient the label does not list empty, instead of entering 0.
- **Recalculate keeps a thin-log answer near the app's own target** (Android + web): until there are enough weigh-ins and logged days, an AI calorie target now stays within 12% of the formula target, or of the measured burn plus goal pace. An answer far below or above is pulled to the edge of that range, and the result sheet shows the change. With enough logs the model's judgment stands as before. A locked calorie target is left untouched.
- **Every file import reads a file saved with a byte order mark** (Android + web): a diary file edited on Windows and saved as UTF-8 was refused as invalid. The diary, body metrics and sync document imports now read it. On Android, a calories value written as 500.0 was read as 0; it now reads as 500.

## [6.6.2] - 2026-12-17

### Added

- **Tracker cards can sit above the diary** (Android): Settings → Display → Customize Home gains a Tracker position option, so the water, fasting, nicotine and caffeine cards can sit above the food log again or stay below it. The default stays below the diary. Follows Codeberg [#229](https://codeberg.org/fitguy/Chompass/issues/229) by @burdick-ryan

## [6.6.1] - 2026-12-17

### Fixed

- **Health Connect duplicate rows can be traced** (Android): the app now logs its Health Connect nutrition writes, deletes and reads, so a duplicate row can be traced from a logcat.

## [6.6.0] - 2026-12-17

### Added

- **Body fat and muscle split by upper and lower body** (Android): the Beurer BF105 now reports upper and lower body fat and muscle next to the whole-body values, so the composition section shows the split between the two halves. The new values import with the rest of the weigh-in.
- **More scales sync** (Android): the Renpho QN-Scale is now recognised, and SWAN scales that stream in 0.1 kg steps read the right weight instead of a tenth of it.

### Fixed

- **Retrying a scale sync no longer repeats the slot list** (Android): a dismissed or failed sync left its Bluetooth connection open, so the next attempt received every scale notification one more time. After a few retries the slot picker listed the same profiles over and over and the PIN prompt came back. Each run now closes its connection when it ends.
- **Screens follow a language change without a restart** (Android): dates, numbers and uppercased labels now use the new language as soon as it is picked, instead of keeping the old one until the screen was reopened.
- **On-device model downloads finish again** (Android): the Gemma 4 E2B and E4B downloads now verify against the current model files, so a download that reached the end no longer stalls at 95% and retries. Closes Codeberg [#228](https://codeberg.org/fitguy/Chompass/issues/228) by @mcguiredg4878
- **The Health Connect row follows its setting** (Android): the Trackers hub now paints the Health Connect toggle from the stored setting, so it no longer reads off after a sync or a late write. Follows Codeberg [#203](https://codeberg.org/fitguy/Chompass/issues/203) by @LeonardoKopeski

## [6.5.1] - 2026-12-12

### Added

- **Reset diary keeps your foods** (Android and web app): Settings now has a Reset diary action next to Delete all data. It clears food entries, weights, body measurements, water, nicotine, caffeine, notes, and untracked days, so a new tracking cycle can start without re-entering custom foods. Your profile, goals, favorites, and recipes stay, and foods you never marked as favorites are saved into favorites first. Delete all data still wipes everything. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg [#207](https://codeberg.org/fitguy/Chompass/issues/207)
- **Serving amounts can step coarser** (Android): Settings → Food & Entry → Serving size gains a Serving wheel step of 1, 5, 10, or 25 g, so a 200 g or 600 g portion takes a few flicks instead of hundreds of 1 g rows. The default stays 1 g. Tap the value to type an exact amount at any step. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg #139.

### Fixed

- **TalkBack announces the meal-prep toggle as one control** (Android): the toggle and its row are no longer two separate stops. By [@DontBlameMe](https://codeberg.org/DontBlameMe).

## [6.5.0] - 2026-12-12

### Added

- **Any meal can be marked as meal prep** (Android): with meal planning on, the food logging screens gain a Mark as meal prep toggle next to the time setting. Turn it on and the entry saves as planned prep at any time of day, even a time that has already passed. It shows as planned and becomes eaten when you tap Log now. The toggle also appears when editing an existing entry, so a logged meal can be turned into prep and back. By DontBlameMe. Closes Codeberg [#204](https://codeberg.org/fitguy/Chompass/issues/204) by @cilgin
- **Recipes can be logged as a one-time variant** (Android): the tune button on a saved recipe in Saved Meals → Recipes opens the recipe builder for that one log. Change ingredient amounts, swap, add or remove ingredients, then tap Log Now. The saved recipe stays as it is and no new saved recipe is created. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg [#200](https://codeberg.org/fitguy/Chompass/issues/200) in part.
- **Recipes carry cooking notes** (Android): the recipe builder gains a cooking notes field for preparation steps and personal notes. Notes save with the recipe and ride sync and export like the rest of the recipe. The web app carries the field through sync too, ready for a future editor. By [@DontBlameMe](https://codeberg.org/DontBlameMe).
- **Meal plans import from Tandoor** (Android): the Tandoor import sheet gains a Meal plans mode. Pick the coming week or the coming 30 days, choose plans, and they land as planned entries on their plan dates. Recipe-linked plans carry the imported recipe nutrition, and plans with only a title or note arrive as name-only planned entries. Importing the same plans again skips the entries it already created. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Follows Codeberg #197.

### Fixed

- **The web app reloads offline** (web app): the service worker now precaches every module the app shell imports, so a reload without a connection no longer shows the load-failed screen.
- **Settings keeps your tracker toggles in sync** (Android): the Trackers hub now follows the stored settings, so a sync apply or a late write no longer leaves stale rows until the screen is reopened.
- **Undo keeps the food photo** (Android): deleting a food entry and tapping Undo no longer loses its photo.
- **Entries near a month boundary stay visible** (Android): an entry logged near midnight at a month edge no longer disappears after a timezone change.
- **The saved-food snackbar clears** (Android): dismissing it no longer replays it.
- **A failed background write no longer crashes the app** (Android): fire-and-forget home actions now log the failure instead of taking the process down.
- **Shared meals keep their serving units and ingredients** (web app): re-logging a shared meal no longer drops its constituents or serving options.
- **Body composition rides the body-metrics export** (web app): scale composition rows are included on export and import.
- **Charts use your local day** (web app): weight, body-fat, and composition charts no longer shift a late-evening entry to the next day.

### Changed

- **The app is easier to read and navigate** (Android): spacing, contrast, and copy pass across Home, Progress, Settings, Coach, and onboarding; onboarding gains Skip and Finish; Settings search covers more terms.
- **New web-app strings are translated into German and the new controls carry screen-reader labels** (web app).

## [6.4.1] - 2026-12-11

### Added

- **Each AI feature can use its own provider** (Android): food photos, food text, the AI Coach and goal recalculation can now each be pinned to a different AI profile, so a vision model can handle photos while a cheaper model handles Coach and goal recalculation. Features you leave unset keep using the active profile, so nothing changes until you set one. Follows Codeberg [#177](https://codeberg.org/fitguy/Chompass/pulls/177) by [@friskchen](https://codeberg.org/friskchen).

### Fixed

- **Sync no longer drops what you log while it runs** (Android): a meal, water, note, nicotine or caffeine entry, favorite or recipe logged during a WebDAV sync now survives the sync. Before, the sync wrote back the snapshot it started from and deleted anything added in between.
- **Body-fat readings survive the trip from the web app to Android** (web app): the web app now exports body fat as the percentage Android expects, so a reading no longer disappears when you import the file.
- **Delete all data clears everything** (web app): daily notes and scale-composition readings are now cleared too.
- **The web app keeps the vision model you picked** (web app): a configured vision model no longer falls back to the text model after a reload.
- **On-device photo analysis keeps working after the first photo** (Android): the second and later photos no longer stop with "not enough free memory" while the model is already loaded.
- **On-device photo analysis stays offline** (Android): a photo analysed on the phone no longer looks its barcode up on Open Food Facts.
- **Importing a diary or body-metrics file no longer stalls the screen** (Android): the file is read and parsed off the main thread.

## [6.4.0] - 2026-12-11

### Added

- **Supplement reminders** (Android): add creatine, vitamins, or any supplement by name under Settings → Trackers & Reminders → Supplements, turn each one on or off, and set one or more times a day to be reminded. Reminders only. Nothing is logged when one fires, and there are no streaks to keep. By DontBlameMe. Closes Codeberg [#201](https://codeberg.org/fitguy/Chompass/issues/201) by @cilgin

- **New ingredients can be given their own macros** (Android): a hand-added ingredient in a meal now opens an editor for calories, protein, carbs and fat, so it no longer stays at 0 kcal and forces you to adjust the meal totals.
- **Recipes import from Tandoor** (Android): Saved Meals → Recipes gains an import option for a self-hosted Tandoor instance. Enter the host and an access token, pick recipes from the list, and they land in Saved Meals as named meals, ready to log. Recipes without nutrition values in Tandoor arrive with ingredient names and amounts only. This covers recipes only, not meal plans or Tandoor products. By DontBlameMe. Follows Codeberg [#197](https://codeberg.org/fitguy/Chompass/issues/197) by @Maxnet

- **Progress bars show a 10% tolerance band around the target** (Android and web app): the macro and nutrient average bars now shade the ±10% zone around the goal with a tick at the goal itself, and the daily calorie chart shades the same zone around each day's goal on Android and around the flat target in the web app. A bar that reaches into the shaded zone is close enough, a pale bar is still under it, and a bar past the zone turns the over color. The numbers still show the exact average and goal. By DontBlameMe. Closes Codeberg [#206](https://codeberg.org/fitguy/Chompass/issues/206) by @LeonardoKopeski

- **Pasted nutrition text becomes food rows** (Android): Add Food → More → Quick Paste takes a line such as `牛肉饭55蛋白30碳水15膳食1500大卡45脂肪` or `Chicken 350 kcal protein 30g carbs 20g fat 8g`, parses the name and the five macro fields on the device with no AI call or network request, and shows them in editable fields before anything is saved. Paste several foods, one per line, and each line gets its own editable row. Lines that do not parse or are missing values stay flagged in the preview and block saving until you fix them, and a 0 kcal row is refused like manual entry. kJ and 千焦 are converted to kcal, duplicate or unit-mismatched values are flagged instead of guessed, and rows are only written to the diary when you tap Save. The parser reads English and Simplified Chinese nutrition text. By [@friskchen](https://codeberg.org/friskchen) and DontBlameMe. Closes Codeberg [#165](https://codeberg.org/fitguy/Chompass/issues/165) by @NiklasMM

### Fixed

- **Later today can be planned, not eaten** (Android): with meal planning on, logging or pasting a meal for a time later today now shows it as planned instead of already eaten. The meal becomes eaten when you tap Log now. By DontBlameMe. Follows Codeberg [#204](https://codeberg.org/fitguy/Chompass/issues/204) by @cilgin

- **Typed entries take less space** (Android): typing a calorie, macro, weight, limit, date or time value no longer leaves a tall empty gap around the input. From Codeberg PR [#196](https://codeberg.org/fitguy/Chompass/pulls/196) by [@PhilipWhiteside](https://codeberg.org/PhilipWhiteside).

- **Settings keeps your targets on screen** (Android): the Calories & macros rows now follow the stored profile instead of a one-time snapshot, so a slow or failed profile read no longer leaves the section empty for the rest of the session.

- **Swiss food search shows omega-3** (Android): foods from the Swiss Food Composition Database now carry omega-3 (ALA + EPA + DHA), so salmon, flaxseed oil and the other database hits no longer show it as missing. Vitamin K and added sugar are not published by the Swiss database, so those stay blank.

- **Checking off a meal-prepped item records the time you ate it** (Android): tapping the tick on a planned item now stamps the current device time and the meal slot for that time. Before, an item planned for today or an earlier day kept its planned time, so the diary showed the prep time instead of the meal time. By DontBlameMe. Closes Codeberg [#199](https://codeberg.org/fitguy/Chompass/issues/199)

- **Clearing a body-fat reading keeps the accuracy you typed** (Android): the Clear action now saves the accuracy value you entered instead of dropping it.

- **Fixed Launcher Icon holds through dark mode** (Android): with the switch on, the home-screen tile now stays the brand icon when the system changes between light and dark mode, so it no longer swaps on its own and vanishes from launchers that react badly to a swap. Closes Codeberg [#221](https://codeberg.org/fitguy/Chompass/issues/221) by @debitux

Thanks to @DontBlameMe for the twelve PRs in this release.

## [6.3.1] - 2026-12-02

### Changed

- **The model pickers offer each provider's current models** (Android and web app): Gemini, OpenAI, Claude, Grok, Mistral, Together, Hugging Face, Fireworks and Ollama Cloud now list the models those providers serve today, and models that were retired or replaced are gone. OpenAI's fallback model is now gpt-6-luna, and Ollama Cloud's is kimi-k3.1-pro.

- **Speech-to-text defaults stay on supported models** (Android): OpenAI transcription now defaults to gpt-transcribe and AssemblyAI to universal-3-6-pro. Both replace models that are being shut down or are no longer documented.

- **The built-in provider directory is current** (Android): when you add an OpenAI-compatible provider, the suggested endpoint and the vision model list come from the current provider list.

### Fixed

- **Swiss food search shows vitamin A** (Android): foods from the Swiss Food Composition Database now carry vitamin A (retinol activity equivalent), so carrot, spinach and the other database hits no longer show it as missing.

- **The web app cannot stay stuck on an old cached version** (web app): the update toast is no longer the only way forward. An update that installs while the app is closed now applies at the next launch by itself, and when the served version is newer but the browser keeps starting the cached copy, the toast names that newer version and Reload clears the cached app files and reloads. The diary, settings and provider keys are not touched. Settings → About keeps showing the version you are on.

- **The Add Food search box shows long text** (Android): the top field wraps as you type or paste a list instead of scrolling sideways, and grows up to four lines. After that the rest scrolls inside the field, so the tool buttons and results stay on screen. A pasted list with line breaks starts the analysis at once, and Enter still does. Closes Codeberg [#191](https://codeberg.org/fitguy/Chompass/issues/191) by @burdick-ryan

- **Scanned products pick up later Open Food Facts corrections** (Android and web app): a barcode result was kept for good after the first scan, so a product whose Open Food Facts entry was completed later kept opening at the old values. Results now refresh after 30 days, and a product with no package weight or serving size on Open Food Facts refreshes on every scan while online. Offline scans still open the saved result.

- **The barcode review says when the weight is unknown** (Android and web app): when Open Food Facts has no package weight and no serving size for a scanned product, the sheet opens at 100 g as before, and its notes line now says that amount is a placeholder and to set it from the label. The web app puts the same line in the entry note.

- **Saving a Saved Food closes its editor** (Android): tapping Save in Settings → Saved Foods now closes the editor and returns to the list, so the change you made is visible right away instead of leaving the sheet open with no feedback. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg [#192](https://codeberg.org/fitguy/Chompass/issues/192) by @burdick-ryan

- **Progress stops showing false empty states while it loads** (Android): after a cold start the body and calorie cards wait for the first data read instead of briefly saying there is no weight or no meals yet. The cards render as usual once the saved data arrives.

- **The web app shows which version you run** (web app): Settings → About now lists the version, and the update toast names the version waiting to load, so "did the update arrive?" has an answer in the app.

- **A swipe on the meal-times sheet keeps your edits** (Android): pulling the sheet down while a time change is unsaved shows the discard prompt and leaves the sheet open. Keep editing returns to the meal list, Discard closes the sheet. Closes Codeberg [#195](https://codeberg.org/fitguy/Chompass/issues/195)

## [6.3.0] - 2026-11-26

### Added

- **The weight chart can hide the goal line** (Android and web app): the chart stretches to include the goal, so small changes look flat while the goal is far away. A new *Show goal line* switch turns the goal line off; the chart then zooms to the logged values. On Android the switch also hides the goal line of the body-fat chart. Find it in *Settings → Display → Customize progress* on Android and under *Settings → App & Display → Units & schedule* in the web app. It is on by default. Closes Codeberg [#190](https://codeberg.org/fitguy/Chompass/issues/190) by @NiklasMM

- **Trackers get a Progress card** (Android and web app): turn on water, nicotine, or caffeine tracking and Progress shows their average per logged day for the chosen 1W, 1M, 3M, 6M, 1Y, or All range. Caffeine follows the Home total, including caffeine from food entries. Settings → Display → Customize progress controls which rows appear, offering only trackers that are on now or have past logs. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg [#154](https://codeberg.org/fitguy/Chompass/issues/154)

- **Choose where copied entries go** (Android): copying diary rows now opens a paste sheet instead of a floating paste chip. Pick the day on the week strip, then paste at the rows' original times or at the current time. Scrolling the strip names the month of the week in view. Pasting onto another day switches the diary to it, and an undo snackbar removes the pasted rows. Design and translations by Philip Whiteside. Closes Codeberg [#140](https://codeberg.org/fitguy/Chompass/pulls/140)
- **More scales sync straight into Chompass** (Android): Bluetooth scale sync now also understands generic SIG-standard scales (A&D UC-352BLE, Samsung GP-BELAD001BP0 and other PlainSIG models), Xiaomi Mi Scale v1/v2, and Renpho scales, alongside the Beurer/Sanitas/Medisana families. These three are verified against the upstream driver test suite, not on physical hardware: tell the tracker how yours behaves.
- **A running scale sync survives the screen turning off** (Android): the sync runs as a foreground service with a progress notification while it talks to the scale, so a weigh-in keeps going with the screen off, and a brief connection drop now gets one automatic retry instead of ending the run.
- **Goal phases arrive in the web app** (web app): Settings → Goals gains Goal phases, matching the Android app: plan a cut, maintain or bulk window with its own calorie and macro targets over an inclusive date range. Day goals and the goal journal follow the window as it rolls, Progress shows how each phase went (average change per day, net, days logged), and removing a phase leaves manual day switches alone. It rides the profile, so backups and sync carry it with no format change.
- **Today's numbers stay in the shade** (Android): Settings → Trackers & Reminders → Notifications gains an Ongoing summary switch. It keeps today's calories with a progress bar and your macros in a notification that stays visible and updates as you log, at midnight, and after a reboot. By DontBlameMe. Closes Codeberg [#169](https://codeberg.org/fitguy/Chompass/issues/169)

### Changed

- **Tapping a saved food in Add Food opens the amount right away** (Android): the row is logged at its last or default amount and its edit sheet opens with the serving amount focused, so correcting it is one tap on the keyboard instead of finding the row, opening it and scrolling to the amount. Save applies the change to that row; closing the sheet keeps the logged amount. The Saved Meals sheet behind More options still logs on tap without opening a sheet, and a long-press still reviews first. By DontBlameMe. Closes Codeberg [#159](https://codeberg.org/fitguy/Chompass/issues/159)

- **The Home screen fits more of your day** (Android): the calorie ring keeps its size but sheds the slack around it, so the food log starts higher up; meal headers, the macro row and the View More link now share one margin. The Add Food search field matches the tool buttons beside it, and the meal review sheet's list reads on its own soft background instead of over the ring.
- **Recipes log as one meal** (Android): recipes you build in the app now log the same way imported recipes do, as one named diary row with the ingredients listed inside, instead of one row per ingredient.
- **Your favorited serving is the one-tap serving** (Android): re-logging a favorited food from Add Food suggestions now uses the serving you saved as a favorite, not whatever you logged most recently. The last-logged time still follows your newest diary entry.
- **The calorie target row reads as editable** (Android): in Settings → Calories & Macros the Calories row now carries the same picker glyph as the other editable rows, so it is clear the row itself opens the target wheel next to the Locked chip. Settings → Goals and Settings → Calories & Macros now link to each other, and searching settings for target, limit, manual or custom finds the calorie row. Closes Codeberg [#162](https://codeberg.org/fitguy/Chompass/issues/162) by [@Andr01dx86](https://codeberg.org/Andr01dx86)
- **The calorie ring reads calmer** (Android): the thin tick mark that crossed the ring and the bar at your base budget is gone. The color change between your eaten budget and the burn shades marks that spot now; the planned stretch keeps its marker.
- **Bluetooth scale sync now binds to your scale's saved user profile** (Android, WIP): when the scale asks who is weighing, the sync sheet lists the scale's saved slots to pick from, with a register-as-new-user option, and asks for the slot's 4-digit PIN when the scale wants one. The picked slot and PIN are remembered, so later syncs run without asking again. A Beurer BF 105 weigh-in now lands on the Scale metrics card with the body fat, muscle, water and bone from that step, not weight alone. Other scale families are still experimental. If your scale stalls or refuses the bind, tell the tracker what it did.
- **The meal review sheet opens with just the essentials** (Android): the ingredient list and the full macro table now start collapsed behind one-line summaries, so name, meal, portion and calories come first when you log a meal. Tapping a summary opens the editable rows exactly as before.
- **Planned meals now read on the calorie gauge** (Android): on days with planned meals, the ring shows the planned stretch beyond what you have already eaten, with a "+X planned" caption beside your remaining calories. The ⓘ budget breakdown now explains every color of the ring, including the planned stretch and the burn shades, and the planned stretch is spoken by screen readers.
- **Days flip with a subtle animation** (Android): the date caption now cross-fades when you swipe to another day, and screen readers get previous-day and next-day actions on the calorie card.
- **An empty food log offers Add food** (Android): a day with nothing logged or planned shows an Add food button right on the empty card, instead of text only.
- **Every calorie layout glides** (Android): switching days, logging food, and a change in workout burn now spring the ring or the bar, including the planned stretch and the burn shades, and the calorie figures slide instead of snapping.
- **Ingredient rows take less room** (Android): each ingredient in the meal editor now shows its name on one line, without a tall outlined field, so three ingredients fit in the list where two used to.
- **The scale sync sheet explains what the scale wants** (Android): when the scale has no saved profiles, the sheet says to create one on the scale itself (SET button, pick a slot) or register a new profile from the phone; a refused 4-digit code explains the mismatch and offers registering a new profile instead; and a scale that keeps failing to connect because of a stale pairing gets an unpair instruction with a button that opens Android's Bluetooth settings.
- **Scale discovery scans smarter** (Android): the sync first scans for the Bluetooth services the supported families advertise, then falls back to a full scan. Supported scales are found sooner, and scales that stay quiet are still found.
- **The photo note check asks once** (Android): when you analyze a photo without a note, the "Analyze now?" confirmation now appears only the first time. After you confirm once, later noteless single-photo logs run straight through; photos with a note and multi-photo logs still get their checks. Turning "Ask for a photo note" off and back on in Settings → Food & Entry brings the check back.
- **Dates can be typed** (Android): date wheels gain the time picker's tap-to-type: tap the wheel to type the digits in your region's order (month/day/year or day/month/year), so jumping back a few weeks no longer means flicking through every month.
- **Saved meals log on tap** (Android): tapping a saved meal or recipe in the list logs it right away; a long-press still opens the full review sheet.
- **The calorie ring opens on the day type** (Android): with Health Connect, a training morning shows that day type's usual burn from the start. The number stays there unless you switch. If this hour looks much more like another day type, Home asks. A day with no type still starts at your usual burn and moves toward a lighter or harder day only when the same hour of past days supports it.

### Fixed

- **The last diary entry no longer hides under the bottom bar** (web app): the page reserved the bottom chrome (nav, install banner, add button) inside the first screenful only, so with enough entries the last row ended under the bottom navigation and the floating add button covered part of it. The page now grows with its content and Home reserves the add-button zone, so every entry scrolls fully clear, on phones and on the wide layout alike. Closes Codeberg [#182](https://codeberg.org/fitguy/Chompass/issues/182)
- **The "missing nutrition data" banner no longer covers Save on other pages** (web app): Home's fill-gaps reminder ("3 meals are missing nutrition data") stayed on screen on every other page, and its fixed strip sat over the top of the Edit Entry form's Save button. Tapping Save there opened the banner's sheet instead. The banner now belongs to Home only and is removed as soon as another page opens. Closes Codeberg [#181](https://codeberg.org/fitguy/Chompass/issues/181)
- **Save on the Edit Entry form always resolves now** (web app): tapping Save could silently do nothing in two ways. Decimal grams below 10 (0.25 g sugar, 1.65 g saturated fat) failed the inputs' 0.1 step validation while sitting in the collapsed "more nutrition" section, where the browser could not focus them to explain. Save just did nothing; those inputs now accept any decimal. And the browser's own submit block fired before the app could react, so the form now checks itself on submit: collapsed sections open and the offending field gets the standard focus and message.
- **Open Food Facts products that publish "prepared" values only now resolve** (web app and Android): some labels, like instant noodle mixes, print nutrition as prepared, and Open Food Facts stores only those values, so both apps showed the product as having no nutrition at all. Lookups now fall back to the prepared values when the product has no as-sold macros, prefer the as-sold values when both are published, and say so on the entry. A product without a labeled serving opens at 100 g of the prepared food, never at the whole package. Android search results follow the same rule. By DontBlameMe. Closes Codeberg [#176](https://codeberg.org/fitguy/Chompass/issues/176)
- **Barcode scanning now works on browsers without a built-in detector** (web app): on those browsers the scanner showed a single frozen frame and fell back to manual entry, because the app's content security policy blocked compiling the bundled barcode reader. The policy now permits WebAssembly compilation only (JavaScript eval stays forbidden), so the bundled reader takes over automatically wherever the browser has no working native detector.
- **A prescribed calorie target is reachable** (Android): a target outside the automatic floor and ceiling, such as a clinician's 1,700 kcal, can now be set on the Calories wheel, in the onboarding plan editor, and from the Recalculate result sheet. A value under the safety floor still asks for confirmation first. By [@DontBlameMe](https://codeberg.org/DontBlameMe). Closes Codeberg [#162](https://codeberg.org/fitguy/Chompass/issues/162)
- **Add Food now says when Open Food Facts had no match** (Android): when the Open Food Facts search came back empty, the search sheet stayed silent, so results from the bundled USDA and Swiss databases read as if those were all the app has. A "no matches in Open Food Facts" note now appears under the databases heading. Relevant right now: Open Food Facts' search service has been returning empty results for products added after late 2024, an upstream outage on their side. Barcode scans use a different, live endpoint and are unaffected.

- **Sync from scale can finish a Beurer BF 105 weigh-in** (Android): finding the scale no longer drops the connection, and a reading that has no notification support no longer closes the app.
- **Fluid ounces read right on the water card** (Android): an empty day showed "1 fl oz" instead of 0, and an 8 fl oz serving stored one ounce low and read back as 7. Conversions now round both ways, and the water goal rows in Settings show fluid ounces when your units are imperial, with a fluid-ounce goal wheel to match. Closes Codeberg [#163](https://codeberg.org/fitguy/Chompass/issues/163) by [@burdick-ryan](https://codeberg.org/burdick-ryan)
- **Dialog buttons wrap in long languages** (Android): pairs like the Russian keep-editing and analyze-anyway buttons no longer clip off the dialog edge. The buttons wrap onto a second line when both labels do not fit on one. Closes Codeberg [#164](https://codeberg.org/fitguy/Chompass/issues/164) by [@rttnsprt](https://codeberg.org/rttnsprt)
- **Burn bands shade over each other** (Android): on the calorie arc and the bar, each band covers the one under it, and every visible end stays rounded. A partial eat no longer ends in a square cut, and the join between bands no longer pinches or leaves a rectangular nick.
- **The planned stretch no longer ends in a white line** (Android): that line was the planned-end mark, and it only showed on a day where planned food sat past what you had already eaten. The rounded end of the stretch is the mark now.
- **The active-burn line stays inside the arc** (Android): the line under the calorie number is shorter in every language, and a long day-type name shrinks to fit instead of running past the end of the arc.
- **The plan-building screen can be left while it works** (Android): during onboarding, your nutrition plan is built while an animated checklist plays. When the AI answer takes a while, the back arrow at the top now stays available, so you can go back to the previous step instead of waiting. Continuing afterwards restarts the build cleanly.
- **Delete-undo no longer fights the Add button** (Android): the "Food removed" snackbar now appears above the floating Add button instead of underneath it, so tapping Undo always undoes instead of opening Add Food, and the undo window stays open for 10 seconds instead of 4.
- **The camera shutter reads to TalkBack** (Android): the in-app camera's round shutter button now announces "Take photo" to screen readers and automation instead of being an unlabeled circle.
- **The ambient background stands still when your phone does** (Android): with animations removed in developer options or battery saver on, the wax field's tilt parallax now stops together with the wax drift, instead of redrawing the screen forever while the app sits idle.
- **Unit switches keep the true amount** (Android): converting an entry to another unit (cups, oz, pieces) could silently round the stored amount: a 200 g ingredient shown as 7.14 oz came back as 7.1 oz with recalculated macros after saving. The stored amount now matches the value the picker shows, and the macros follow that same value.
- **No more duplicate launcher icon** (Android): if the launcher icon was mid-switch when the app got interrupted (for example stopped by Android right after being backgrounded), two Chompass entries could remain in the app drawer; the next start now removes the leftover one. Closes Codeberg [#173](https://codeberg.org/fitguy/Chompass/issues/173)
- **The paste sheet starts on today** (Android): copying diary rows while viewing another day no longer targets that day: the sheet opens on today, and the week strip still switches the target. Closes Codeberg [#171](https://codeberg.org/fitguy/Chompass/issues/171)
- **Barcode items open with the package weight** (Android, web app): when a barcode product has no labeled serving size, the review sheet showed "1 package" with the fallback 100 g totals, and only changing the quantity or saving set the real weight. The package size is now the portion basis, so a 250 ml drink opens as 1 package = 250 g with the macros to match. Closes Codeberg [#168](https://codeberg.org/fitguy/Chompass/issues/168)
- **Home display toggles stay put** (Android): on Settings → Home display, a toggle like "Full nutrient names" could flip back on its own while the screen was still loading in the background. The setting you pick now stays picked.
- **The store description names the GPL** (F-Droid): the listing text no longer says the app is MIT licensed. It is GPL-3.0-or-later, the same license as the app.

## [6.2.0] - 2026-11-04

### Added

- **Offline product data packs** (Android): Settings → Food & Entry → Offline product data can download two optional barcode packs — USDA branded foods (GTIN) and Open Food Facts Germany. When Open Food Facts doesn't know a barcode, or the network is down, the scan answers from the pack with name, brand and calories for the serving. Downloads come straight from this project's release page, Wi-Fi-only by default, and scans themselves never query anywhere new. Pack data: USDA FoodData Central (public domain) and Open Food Facts (ODbL).
- **Pick a classic docked bottom bar** (Android): Settings → Display gains a Navigation bar row with two styles: the floating pill (still the default) and a classic docked bar pinned to the screen edge. Both run the same tabs, so the update badge and back behavior are identical either way. Closes Codeberg [#158](https://codeberg.org/fitguy/Chompass/issues/158)
- **Export settings to a file** (Android): Settings → Data & Backup gains a Settings backup section. Export settings writes your preferences to a Chompass-settings.json document you pick, then reads it back to confirm the copy. Export only: there is no import path, and anything key-shaped (API keys) never leaves the device. Closes Codeberg [#117](https://codeberg.org/fitguy/Chompass/issues/117)
- **Sync weigh-ins straight from your Bluetooth scale** (Android, **WIP**): Progress → Scale metrics gains a Sync from scale action. Chompass asks for the nearby-devices permission once, finds your scale over Bluetooth (step on it to wake it), and imports the new weigh-ins it reads — no CSV export detour. Works with a range of Beurer, Sanitas, SilverCrest, Crane and Medisana scales on Android 12 or newer. **WIP:** the first device test found the scale but the sync never bound to the scale's saved user profile (the scale-side user/PIN handshake is not wired yet), so treat the import as experimental until the follow-up lands.

### Changed

- **Anthropic starts on the Claude 5.5 models** (Android and web app): the Anthropic provider now defaults to Claude Haiku 5.5, with Claude Sonnet 5.5 next; the earlier Claude models stay in the list. The web app carries the same defaults. Closes Codeberg [#147](https://codeberg.org/fitguy/Chompass/issues/147)
- **Coach quick prompts, your way** (Android): Settings → Coach → Quick prompts can reorder the chips above the Coach input, remove the ones you never use, add your own one-tap prompts, or hide the strip entirely. Custom prompts are plain text sends, so the editor works with AI features off. Closes Codeberg [#155](https://codeberg.org/fitguy/Chompass/issues/155)
- **A separate Food model for logging** (Android): Settings → AI's Model overrides gains a Food model row beside Vision model and Coach model. Pin a cheap, fast model for meal logging, What if? and goal recalculation while Coach stays on a stronger one — useful when logging runs through dozens of calls a day. Unset, every feature keeps using the profile's main model as before. Closes Codeberg [#148](https://codeberg.org/fitguy/Chompass/issues/148)
- **A launcher icon that follows the system theme** (Android): in system dark mode the home-screen tile switches to the plum tile with the glow mark; in light mode it stays the cream brand tile. Themed icons, the fixed-icon switch and shortcuts are unaffected.
- **AI provider switching asks first** (Android): switching the provider now confirms before it clears the profile's API key, endpoint and vision, Coach and Food model picks, instead of dropping them without a word.
- **A clearer AI settings screen** (Android): the Advanced section splits into Model overrides and AI features, the read-timeout row shows when a profile override is active, the model list shows loading and error notes for providers that read their catalog live with a Refresh button, and the fallback profile gets a row on the AI screen.
- **Steady rounded corners on growable cards** (Android): multi-row cards, note boxes and the coach input keep fixed rounded corners as they grow, so expanded content no longer clips under oversized circular corners.

### Fixed

- **Scrolling to the bottom of the diary leaves breathing room above the Add button** (Android): at the end of the food log the last entry's bottom edge touched the floating Add button. The gap there now matches the gap between the navigation pill and the button, so the button floats clear of both.
- **Repeat barcode scans are quick again** (Android): the product photo was re-downloaded from Open Food Facts on every scan of the same code even though the nutrition data was already cached on-device. The first scan now stores the photo too, and later scans render it from disk with no network request. Closes Codeberg [#160](https://codeberg.org/fitguy/Chompass/issues/160)
- **Connection errors name the host that failed** (Android): when the AI host's name doesn't resolve, the error now names it and points at VPN, private DNS and ad-blocking DNS filters as the usual causes. Closes Codeberg [#116](https://codeberg.org/fitguy/Chompass/issues/116)
- **Settings search finds Saved foods** (Android): searching settings for "favorites" or "saved foods" turned up nothing because the Saved foods row was missing from the offline search index. Closes Codeberg [#161](https://codeberg.org/fitguy/Chompass/issues/161)
- **A deleted planned meal can be undone** (Android): long-pressing a chip on the Plan week canvas now shows an Undo note that puts the meal back in its place.
- **The Progress tab no longer flashes placeholders when you return** (Android): charts render immediately again on tab switches instead of empty frames.
- **The goal wheel matches the other pickers** (Android): the goal phase wheels used narrower rows than every other picker in the app; they now share the same row height.
- **The fasting card gets its own accent** (Android): the fasting tracker's icon, progress bar and button use a plum accent of their own, like the water and caffeine cards, instead of the theme primary.

## [6.1.1] - 2026-11-03

### Changed

- **The calorie hero takes its color from your theme** (Android and web app): the eaten arc and the compact bar now run from your theme color to a slightly lighter tint of it instead of one flat band, so the ring gains depth as it fills. Every theme color gets its own ramp, and the web app's light theme uses the deeper accent for the arc instead of the pale one.
- **The site hero glows in brand colors** (site): the live-demo backdrop behind the phone was still tinted with the old teal-green; it now glows with the plum and peach brand tones.

### Fixed

- **Scale metrics can be logged before any scale reading exists** (Android): the log action lived inside the Scale metrics card, and that card only appeared once a reading had arrived from Health Connect, a scale export, or sync. The card now shows the log action and the estimated muscle mass even with no readings, so a fresh install or a weight-only profile can log bone mass, body water, muscle mass and the visceral-fat rating by hand. Closes Codeberg [#153](https://codeberg.org/fitguy/Chompass/issues/153)
- **The Add button no longer covers the last diary entry** (Android): at the bottom of the food log the last row's nutrition chips sat behind the floating Add button. The list now scrolls past it. Closes Codeberg [#156](https://codeberg.org/fitguy/Chompass/issues/156) by [@Spacellary](https://codeberg.org/Spacellary)
- **New food entries scroll into view after logging** (Android): with the standard food log order a newly logged row could land off-screen, so the entry just saved stayed invisible until a manual scroll. Logging now scrolls the new row into view. The edit sheet brings the serving card into view when it would open below the fold, and the manual entry dialog lifts above the keyboard so its fields stay reachable while typing. Closes Codeberg [#159](https://codeberg.org/fitguy/Chompass/issues/159) by [@NiklasMM](https://codeberg.org/NiklasMM)
- **Derived body-fat estimates show one decimal** (Android): the US Navy and relative fat mass estimates on the measurements screen rounded to whole percent while the other body metrics show decimals. They now show one decimal too.

## [6.1.0] - 2026-11-02

### Added

- **A new Chompass mark** (Android, web app and site): the compass ring now has a bite taken out of it, and the needle points into the bite. It is the launcher icon, the splash screen and the welcome screen. On the welcome screen it draws itself, spins the needle three turns, and settles into a gentle sway. About gains the mark above the wordmark, whose "o" is a bite of its own, and the line every compass needs: "Every bite, on course."
- **Plum, the new default theme** (Android and web app): a warm plum accent replaces teal as the default, with Peach beside it in Settings → Display → Theme Color for anyone who prefers the warmer end of the palette. Every existing theme color is still there.

### Changed

- **A warmer palette across the app** (Android and web app): light mode is cream instead of lavender-white, dark mode is plum instead of gray-violet, and text is ink on cream or blush on plum. A fixed theme color now keeps those warm surfaces. Only System still follows your wallpaper's colors. The launcher icon is a cream tile with the mark, shown with your launcher's themed-icon treatment when that is on.
- **Fixed Launcher Icon** (Android): the switch still keeps the brand icon, and its description now says so instead of naming teal.
- **A smoother ambient background** (Android and site): the wax keeps drifting at about 24 frames a second once you stop touching the screen, instead of dropping to 15, so it stops looking stepped. Battery saver and animations-off still freeze it.

### Fixed

- **Bitten "o"** (Android): the bitten "o" in the About wordmark now sits on the baseline like it does on the website, instead of riding a little high.
- **The web app and site now carry the new brand properly** (web app and site): the web app's welcome screen plays the same draw, needle spin and chomp as the app, and its About page shows the mark above the bitten "o" wordmark. In the light theme, links, icons, the selected day and the main buttons used the pale pink accent on cream and were hard to read. They now use the deeper plum. The browser toolbar follows the page instead of showing the old teal band. On the site, the header mark is drawn as crisp vector art, the wordmark uses the brand type, and the glow behind the page is plum and peach instead of the old teal-green.

## [6.0.1] - 2026-11-02

### Added

- **Back up to a local folder** (Android): Settings → Health & Data → Sync gains a Local backup section where you pick a folder. Chompass writes Chompass-sync.json there, and replaces the previous backup only after the new copy is written and checked. Back up on open does that once a day when you start the app. Enable local backup turns the whole feature off at any time without losing the chosen folder. Photos stay out of the file. Closes Codeberg [#150](https://codeberg.org/fitguy/Chompass/issues/150) by [@DontBlameMe](https://codeberg.org/DontBlameMe)
- **Save a photo to favorites without logging it** (Android): a photo review now has the same Save to favorites action as a barcode review, so a packaged food the scanner misses can be kept for later and logged when you eat it. Follows Codeberg [#126](https://codeberg.org/fitguy/Chompass/issues/126) by [@burdick-ryan](https://codeberg.org/burdick-ryan)
- **Muscle mass from your profile when your scale can't send it** (Android and PWA): Health Connect has no muscle-mass record, so a scale that measures muscle — a Beurer BF 105, for example — can never deliver it. Progress now shows an estimated muscle mass next to the other scale readings, worked out from your weight, height, age and sex, whenever your scale has never sent a real muscle reading. It is within about 3 kg, reads in kilograms and as a share of your body weight, and never changes your calorie or protein targets. A muscle mass you log or import still wins over the estimate.
- **A separate model for Coach** (Android): Settings → AI → Advanced gains a Coach model row beside Vision model, so you can pin one model for conversations and keep another for everything else. Food logging, What if and goal recalculation stay on your main model. Leave it unset and Coach uses the main model exactly as before; switching to another provider or AI host clears it along with the vision model.

### Changed

- **Coach input lines up with the navigation pill** (Android): the message field is the same height as the bottom pill, and the space under it matches the space above it, between the field and the suggestion chips. The update mark on Settings sits on the corner of the gear, and the gear's center no longer shows the background through as a pink speck. Closes Codeberg [#149](https://codeberg.org/fitguy/Chompass/issues/149) by [@Spacellary](https://codeberg.org/Spacellary)

### Fixed

- **Scale body-composition readings from Health Connect show up** (Android): bone mass, total body water and lean mass that your scale already wrote to Health Connect were never readable, so Progress stayed empty for them. The next time you open Chompass, Health Connect asks for those reads if you were already connected. Muscle mass and the visceral-fat rating still only arrive from a scale export or manual entry. Health Connect has no record for either.
- **A deleted day type no longer shows as a long id** (Android): under Progress → Adherence → By day type, a row could be labelled with the day type's internal id once that day type had been removed from your plan and the journal had no name for it. That row now reads Day type, and the colored dot beside it still tells the day types apart. Rows for day types that still exist, or that kept their name in your journal, are unchanged.

## [6.0.0] - 2026-11-01

### Added

- **A soft ambient background behind every screen** (Android): color fields that slowly rise and sink like lava-lamp wax, merging and parting as they drift, now sit behind Home, Progress, Coach, Settings and every pushed screen, and the bottom bar frosts them like the rest of your content. Follows the new Ambient background toggle in Settings → Display (on by default), with a Subtle/Balanced/Vivid intensity choice; the drift pauses itself in battery saver and when system animations are off.

- **Frosted glass behind floating panels** (Android): the new Frosted glass toggle in Settings blurs the content behind floating panels such as the Add Food results header. It is on by default, with a Light/Medium/Strong frost strength choice; turning it off draws a solid tint instead.

- **Scale body-composition metrics** (Android and PWA): Progress now shows bone mass, total body water, muscle mass, lean mass and the visceral-fat rating when your scale reports them, with one card per metric, the current value, the change over the selected range, and a water percentage against your latest weigh-in. Readings arrive from Health Connect, an openScale CSV export, sync, or the Scale metrics entry in Progress. Nothing appears for anyone without such a scale. Exported and synced files carry the readings so both apps stay in step.

- **Estimated skeletal muscle from tape measurements** (Android and PWA): Measurements shows a skeletal-muscle estimate once upper arm, thigh and calf are logged. The estimate is within about 3 kg, so read it as a trend next to your other tape metrics. It does not change your calorie or protein targets.

- **Updated Claude model list** (Android and PWA): the Anthropic picker gains claude-opus-5-5, claude-sonnet-5-5 and claude-haiku-5-5. Your selected model is unchanged. Closes Codeberg [#147](https://codeberg.org/fitguy/Chompass/issues/147)

### Changed

- **A floating glass navigation pill** (Android): the bottom tab bar is now a rounded glass pill floating over your content, which scrolls on beneath and around it. Progress cards frost over the ambient field, and sheets turn faintly translucent so the ambient background glows gently through them.
- **A calmer, more consistent look across every screen** (Android): cards, sheets, dialogs and lists now share one set of rounded corners and text shades. On tablets and wide displays, screens keep their content at a readable width instead of stretching edge to edge. Every sheet opens on the same surface tone. The message bar that follows an action docks above the navigation pill with the app's rounded corners and a thin outline.
- **Numbers and touches respond with motion** (Android): the Home calorie number counts up when it changes, live counters such as steps, water, fasting and the activity ring roll to their new value, and rows, chips, cards and buttons across Home, Progress, Coach and Settings give a short press animation.
- **Screens and dialogs move with purpose** (Android): opening a settings page or detail screen scales the new page in while the old one fades; switching tabs now slides the new screen in from the side you tapped, with a short fade; dialogs settle in with a short scale. The fasting Start/Stop button, the voice hint and segmented controls animate when their value changes. Opening a page from a tab now moves both pages: the page you leave grows slightly toward you while the new one settles in from a little behind. Pickers and advanced date sections expand and collapse with one shared motion across the app.
- **Sheets and dialogs follow the frost** (Android): bottom sheets such as Add Food and every popup dialog now turn translucent when Frosted glass is on, letting the ambient background glow through, more at Light, barely at Strong. Menus that drop from a sheet button, such as the Add Food more menu, follow the same frost and strength setting. With the toggle off, all three draw fully solid as before.
- **The ambient background becomes yours to shape** (Android): Settings → Display now adds a Drift speed (Calm, Standard or Lively), a palette choice between your theme accent and the macro colors, and a Tilt parallax toggle. The wax swells gently around your finger as you touch a screen and pans a few dp as you tilt the phone, blends its hues without going grey where two fields cross, reaches the top and bottom of the screen instead of leaving them dark, and dims itself on the OLED appearance so black stays black. It also idles at a lower frame rate while you are not touching the screen.

- **Ambient background contrast and saturation** (Android): Settings → Display adds Contrast (Soft, Balanced, Strong) and Saturation (Muted, Natural, Rich). Balanced and Natural keep today's look, including the dim on OLED black. Strong draws a sharper, brighter field and eases that dim, so the lamp stays readable on true black. Rich pushes the colors further from gray.
- **The ambient background gains depth** (Android): the wax now rests at its own vantage point behind each main tab, so switching between Home, Progress, Coach and Settings pans the lamp gently in the direction you're heading, trailing the sliding pages like a backdrop further away. The wax itself looks the same as before.
- **Round press feedback on the tab pill** (Android): pressing a tab on the bottom pill now highlights in a rounded shape around that tab instead of a square flash.
- **Glass under the bottom bar and sheet headers** (Android): content that scrolls beneath the bottom navigation bar or a pinned sheet toolbar now blurs behind the frosted glass, following the Frosted glass toggle. With the toggle off, both draw fully solid as before.
- **Easier to touch, read and hear** (Android): touch targets keep a comfortable size, the smallest text no longer drops below a readable size, dialogs follow the standard Material 3 layout, and screen readers announce actions such as Change meal type on food rows.
- **Chompass is now licensed under the GNU GPL, version 3 or later** (Android and PWA): derived from its MIT-licensed upstream Fud AI with upstream attribution preserved (see NOTICE), the project as a whole now carries a strong copyleft license. Forks and rebuilds must ship their source under the same terms. The in-app About screen, README, website and F-Droid listing all show the new license.

- **Calorie targets use a measured lean mass when your scale reports one** (Android and PWA): a lean-mass reading from the last 90 days now drives Katch-McArdle BMR and the protein cap ahead of the body-fat estimate, because it is the value the formula works from. Older readings fall back to your body-fat reading, then to Mifflin-St Jeor. Turning off Use Body Fat for BMR turns this path off too. Stored goals mark as out of date when the number changes.

### Fixed

- **Updated Groq model list** (Android): the built-in fallback for fresh installs without a saved key now lists Groq's current ids (gpt-oss-120b, gpt-oss-20b, qwen3.8-27b) instead of the retired Qwen 3.6 id, so the Groq default works before you ever open the picker. The live model picker was already unaffected. Follows Codeberg [#132](https://codeberg.org/fitguy/Chompass/issues/132) by [@Yaroslav-Ch](https://codeberg.org/Yaroslav-Ch)
- **Text search sees deeper into Open Food Facts results** (Android): search now fetches a wider result window before the app's own ranking picks the best matches, so brand-qualified products that Open Food Facts ranks just past the old cutoff can show up instead of being cut off. Closes Codeberg [#145](https://codeberg.org/fitguy/Chompass/issues/145)
- **Nutrition cards keep their corners** (Android): the calorie, macro, micronutrient and quantity cards in the food sheets no longer round into giant circles that clipped the calorie row and the value pickers. Grouped cards use the standard card rounding again, while single rows stay pill-shaped.
- **Lists end at the navigation pill** (Android): on phones with a gesture bar, the last card on Home, Progress, Coach and Settings now rests fully above the floating pill with its rounded corners showing, instead of its side edges running straight down into the system gesture area at the bottom of the screen.

## [5.12.1] - 2026-10-28

### Added

- **Export and sync times survive time zones** (Android and PWA): diary exports and synced food rows now carry a UTC timestamp next to the local date and time. Import and sync prefer the instant when reading, so rows land on the right day no matter which device or time zone wrote them. Older files without the field read exactly as before. Closes Codeberg [#122](https://codeberg.org/fitguy/Chompass/issues/122)

### Fixed

- **Photo metadata is stripped from analysis uploads** (Android): photos sent to the AI provider are re-encoded without EXIF metadata such as location, matching what sync and export copies already did. Small images no longer bypass the re-encode.

## [5.12.0] - 2026-10-28

### Added

- **Ollama Cloud as a built-in provider** (Android): Settings → AI provider gains an Ollama Cloud row under Cloud, so an ollama.com subscription works without self-hosting or hand-typing URLs. The model list is the live ollama.com catalog, not a built-in shortlist. Paste your ollama.com API key to use it. Reasoning effort works on models that support it. The local Ollama entry stays as it was.

- **Saved foods manager** (Android): Settings → Health & Data → Saved foods is a searchable, sortable list of every food the app remembers. Open one to fix its saved template, favorite or unfavorite it, hide it from Add Food suggestions, or delete all of its logged rows in one step (the confirm shows the true all-time count before anything is touched). Hidden foods keep their diary history and come back with Unhide. Long-pressing a saved suggestion in Add Food now also offers Save to library (fix the stored values without logging a new row) and Hide from suggestions. Foods that look like duplicates (the same name logged twice, or one product under two names) are flagged as Possible duplicates at the top of the list; merging keeps the name you pick and moves the other's logged rows under it, so its history and day totals land on one food instead of two.

- **Diary export and sync can carry meal photos** (Android and PWA): the export sheet gains an Include photos toggle. With it on, the export is a ZIP holding the diary file plus every meal photo in the range, and importing that ZIP restores the photos. Without it the export file is exactly as before. Meal photos can now sync over WebDAV too: turn on Sync photos in the sync settings and each device uploads its photos and downloads the ones it is missing, on Wi-Fi only by default. Photos are announced to the other device only after their upload succeeds, so a sync never points at a photo that is not there. The web app passes photo references through imports and sync but does not export photos. Closes Codeberg [#122](https://codeberg.org/fitguy/Chompass/issues/122).

### Changed

- **AI hosts are picked by name** (Android): Settings → AI provider lists shortcuts, what is on this phone, your server, and cloud hosts. Bundled OpenAI-compatible hosts are their own rows instead of hiding inside Custom. Picking one shows that host's name, and the key is sent only to the host you pick. A hand-typed address is Other URL. Closes Codeberg [#143](https://codeberg.org/fitguy/Chompass/issues/143).
- **AI settings show only what works** (Android): the "Max response length" knob is gone. The app picks a sensible cap per provider, and thinking models get a larger allowance so an answer is not cut off mid-thought. The read-timeout setting appears only for Ollama and a hand-typed address. Listed hosts and the built-in cloud providers time themselves and ignore it. Timeout and truncation messages no longer point at settings that cannot help.
- **Full nutrient names on any card layout** (Android): Settings → Customize Home → Full nutrient names now applies to the compact bars and the slim cards. Classic cards already showed the full name. On a narrow card a long name yields first, then the unit.
- **Compact food-log rows keep three macros on one line** (Android): a long serving name fades at the end of the calorie line instead of pushing a macro chip onto a second row.

### Fixed

- **Status-bar icons follow the app theme** (Android): with the light theme the clock, battery, and navigation icons now draw dark instead of white-on-white, and switching themes updates them without restarting the app.
- **Onboarding no longer crashes on strict devices** (Android): opening "Manage Health Connect access" from the onboarding Health Connect step on devices that refuse to open Health Connect settings shows a message instead of crashing the app.
- **Coach chat survives slow replies** (Android): chats against slow or self-hosted models no longer fail with a generic "Chat failed" when the answer arrives in small pieces, and a failed send now records why in the device log for support.
- **Saves show up everywhere immediately** (Android): a value saved in one screen now appears right away on other screens opened just after the save, for example the water total after logging a sip, instead of showing the old number until something else saves.

## [5.11.0] - 2026-10-22

### Added

- **Fill missing values one group at a time** (Android and PWA): each row in the fill-missing list gains a picker to ask the AI only for calories, protein, carbs, fat, or the detailed micros. The default still asks for everything the meal is missing, and a focused ask no longer counts as an attempt for the groups it skipped.

### Changed

- **Text sizes match other apps** (Android): body text, list rows, inputs, and dialogs use the standard 16sp base size instead of 17sp, secondary lines drop to 14sp, and dialog and sheet titles drop to 20sp, so text no longer reads oversized next to other apps. Everything still scales with your system font-size setting.
- **Nutrient cards stay readable at any width** (Android): the home nutrient band and slim cards show short labels (P, C, F, Fi, Na, K, …) instead of full words, with the unit beside the label, and the status line becomes a signed delta — "−84" under goal, "+12" over, "✓" when met — instead of "84 left", so nothing is cut off on small cards or large text.
- **Slim cards can spell names out** (Android): Settings → Customize Home gains "Full nutrient names", which shows the complete nutrient name on slim-line cards instead of the short label. With four cards selected, long names still yield first.
- **Manual entry gets a time of day** (Android): the manual-entry sheet gains a time row under the meal section. The entry lands at the chosen time on the selected day, and the meal type follows the time when you have not picked a meal yourself.
- **Activity burn changes reach the widget** (Android): updates to your measured activity average or day-type burn, from adaptive goals, Health Connect, or reseeding, now refresh the home-screen widget without waiting for a food log.
- **Cloud AI survives cold starts** (Android): the built-in cloud providers now wait up to 4 minutes for the first response instead of 60 seconds, so a cold model start no longer fails an analysis. Ollama and custom endpoints keep the timeout from Settings.

### Fixed

- **Fill-missing stops chasing meals it cannot complete** (Android and PWA): meals whose ingredient rows stay empty, like cocktails and some imported recipes, no longer reappear in the missing-values reminder after a fill attempt came up empty. When the AI provider supports ingredient rows, the fill now asks for their values directly; otherwise the meal leaves the reminder list after the first try. The fill list also names the empty ingredient rows instead of showing a blank "Missing" line.
- **Deleted weigh-ins stay deleted** (Android): Health Connect no longer resurrects weight or body-fat readings you deleted when it re-imports them on a later sync. Your most recent deletions are remembered.
- **Progress keeps day-type names** (Android): adherence rows keep the day-type name recorded in the journal when that profile was renamed or deleted, instead of showing a raw id.

## [5.10.0] - 2026-10-21

### Added

- **Pick your body-fat measurement method** (Android and PWA): Settings → Body Fat (Android) and the personal profile form (PWA) gain a method picker for DEXA, 8-electrode BIA, 4-electrode BIA, and tape, plus an editable accuracy override. The method decides how fresh a reading stays (a DEXA scan feeds Katch-McArdle for a year instead of 90 days), how far a single reading can jump before the app waits for a confirming one, and what the AI coach is told about your numbers. Until you pick a method, everything works as before.

### Changed

- **Saved macros always add up to the calorie target** (Android and PWA): every save that writes a calorie target now stores matching macros, whether it comes from a Settings edit, an AI plan, goal phases, or day types. Standard plans raise fat to its floor and let carbs absorb the change; keto lets fat fill and yields protein first. Locked macros stay put.
- **Auto goals re-clamp when your body changes** (Android and PWA): when a new weight or body-fat reading moves your BMR and pushes an automatic calorie target outside the safe range, the app pulls it back in and rebalances, day-type plans included. Manual targets and locked calories are untouched. The safe-range ceiling now scales with your TDEE instead of a flat 6,000 kcal.
- **The scale trend can outweigh the formula** (Android): weight-trend recalculations no longer withhold the trend-implied maintenance calories when the trend and the population formula disagree. The number shows with a note to check logged intake for missing days first. Only a below-floor result or thin logs still withhold it.
- **Protein and fat goals respect valid body fat** (Android and PWA): with a body-fat reading between 3 and 65%, the standard protein goal caps at 2.2 g per kg of lean mass (2.4 while losing) and the fat goal stays at least 20% of calories. Readings outside that window (a 28.0 percent-vs-fraction typo) fall back to the Mifflin-St Jeor formula everywhere.
- **Compact food-log rows handle four macros better** (Android): the macro chips are denser, and with four or more selected they take their own line so the serving line keeps its space.
- **Snackbars follow the theme and swipe away** (Android): the undo and confirmation snackbars on Home and Goals use theme colors and can be dismissed with a swipe.

### Fixed

- **All 17 languages now cover the newer screens** (Android): Arabic, Azerbaijani, German, Spanish, French, Hindi, Italian, Japanese, Korean, Dutch, Polish, Brazilian Portuguese, Romanian, Russian, Turkish, Ukrainian, and Simplified Chinese caught up on everything added since the last translation pass: week planning, Mealie import, the body-fat method picker, fill-missing, the reworked home screen, and the rest. Percent signs no longer show up doubled (±10%% becomes ±10%). The tape-method source label now reads in the app language in Arabic, Hindi, Italian, Russian, and Turkish, and the Mealie import screen labels itself in Japanese; names that are the same word everywhere (DEXA, Compact) stay as they are.
- **Settings search works in your language** (Android): the keyword list behind every settings row is now translated in all 17 languages, so typing "Gewicht", "вес" or "体重" opens the row instead of matching only its translated title. Units and product names (kcal, BMI, WebDAV, Health Connect) stay as they are in every language, so those searches behave the same everywhere.
- **Your app language applies on older Android too** (Android): on Android 8 through 12, notification strings, the daily summary, and the home-screen widget now follow the app language instead of the phone language, and the plural forms for Arabic, Russian, Ukrainian, Polish, and Romanian are complete on Android and web.
- **A malformed app-language list no longer crashes the app** (Android): a cached language list with repeated or empty entries could crash Android's locale parser; the app now parses the list itself and falls back to the system language when nothing usable remains.
- **The progress-bar gauge shades active burn like the arc** (Android): the progress-bar calorie layout now uses the same shading as the ring and arc layouts, so the active-burn part reads the same in every layout.
- **Body-fat readings stay in range** (Android and PWA): the body-fat wheel spans 3 to 65%, saves clamp readings into that window, non-finite entries are refused, and imports drop out-of-range rows. A single jump larger than your method's accuracy no longer moves your profile until a second reading confirms it. Readings you set yourself still apply right away, and a past-dated entry cannot pull the profile backward. Tape-derived entries carry the date of the measurement they came from.

## [5.9.0] - 2026-10-19

### Added

- **Progress now tracks goal phases** (Android): Settings → Goals & Nutrition has a Goal phases screen where you define dated cut, maintain, or bulk windows with their own targets. Every day inside a window uses the phase's calorie and macro goals automatically, and the Progress tab shows each phase's own adherence line (average over or under the phase goal and the net total across the window). Phases compose with day types, survive a keto pause, and their overrides end exactly where the phase ends.
- **A unified body chart on Progress** (Android): weight, body fat, and body measurements share one overlay chart. Chips pick which series to draw, the last one you tapped leads the stat badges, and tapping the chart inspects any logged day.
- **The calorie card can overlay your trend** (Android): the daily calorie bars can draw your weight or body-fat trend behind them, with a legend and a tap tag that shows the real number next to the bar's calories.
- **An adherence card on Progress** (Android): a summary of how closely your logged days landed on their calorie goals, overall, per day type, and per phase, with the share of days inside a ±100 kcal band.
- **Customize Home opens on a sample day** (Android): the screen starts with a preview built from the real calorie gauge, nutrient cards, and food log, and the same preview is a setup step after Health Connect. The sample carries the Today label, a meal header with that meal's macro totals, and a serving line, so its rows wrap the way the real Home does.
- **Pick the calorie gauge layout** (Android): Home keeps its ring by default and gains an arc with the numbers beside it, a compact arc, a plain progress bar, and a hidden option. The choice redraws Home and the preview right away.
- **Pick the nutrient card style** (Android): cards can be compact bars (the new default), slim lines, or the classic cards. Calories can also be shown as a nutrient card. From Codeberg PR [#138](https://codeberg.org/fitguy/Chompass/pulls/138) by [@PhilipWhiteside](https://codeberg.org/PhilipWhiteside).
- **Pick the food-log row style** (Android): the compact row keeps the extra macros on the calorie line at their normal size while the serving line gives up space, and the classic row wraps the macros onto a second line.
- **Layout pickers show every option** (Android): each option draws a small schematic of the layout and applies as soon as it is tapped, with no separate confirm button.

### Changed

- **A tighter body card on Progress** (Android): the weight and body fat toggles are now a scale and a percent symbol, measurement sites use short labels, and the add actions are shortened to Weight and Body fat with a plus icon, right-aligned so they no longer crowd the section title. Raw weigh-ins and body-fat readings now take a faded shade of their series color, matching the calorie overlay's trend dots.
- **Log body measurements from Progress** (Android): each measurement card below the body chart gets a small + in its title. It opens the same value wheel as Settings → Body measurements, so a neck, waist, or hip reading can be logged without leaving the Progress tab; saving writes today's snapshot.
- **A compact calorie hero on Home** (Android): the CALORIES title is gone. The eaten number sits inside the arc with your goal and today's active burn directly under it, the day-type and untracked chips tuck under the Today label at the arc's top left, and the calories left stay in the top-right corner. The card is about 95 dp shorter, so the water, nicotine, and caffeine cards now fit on the first screen.
- **Customize Home follows the order of Home** (Android): rows are grouped under Calorie gauge, Activity, Nutrient cards, and Food log. In Add Active mode the screen explains why the active-burn toggle is absent, macro rows show full names instead of letters, the steps toggle carries its description, and the step goal shows its range. Setup gained the same three layout rows.
- **The steps line moved under the gauge** (Android): with steps on, the counter sits between the calorie arc and the nutrient cards.

### Fixed

- **Goal phases stay inside safe bounds** (Android): a phase target below the calorie floor is lifted to it on save, and the phase wheel can no longer spin below that floor or past the ceiling. The wheel now also shows correct bounds when the energy unit is kJ, and saving the first phase no longer wipes a keto-paused day-type plan: its Training and Rest days come back when the plan resumes.
- **The goal phase editor keeps both buttons on screen** (Android): on phones where the wheel-heavy form filled the screen, `Delete phase` was clipped and could not be dragged into reach, so a phase created in the editor could not be removed. The sheet now caps its height and pins Save and Delete above the navigation bar.
- **Phase edits clean up after themselves** (Android): shortening or deleting a phase now clears the per-day overrides on all days it no longer covers, including days far in the past. Phases that start far in the future apply automatically once their window comes within reach, without a re-save.
- **Progress charts read true** (Android): the trend line on the calorie card sits on the bars' centers at every zoom level, tapping a week bar shows that week's average instead of an empty tag, single weigh-in days render centered, and the body badges no longer show "+0.0 kg" when the selected range has no weigh-ins.
- **The weight chip on the body chart toggles again** (Android): turning weight off now leaves a chip you can tap back on, instead of a permanently selected button that ignored the saved selection. With every chip off, the card shows a short hint instead of an empty chart.
- **A calmer body card header** (Android): the Body title no longer collapses the whole card when tapped. The collapse arrow is gone; the add actions stay.
- **The calorie chart starts where your log starts** (Android): on the All range the chart now spans from your first logged meal to today instead of padding years of empty space.
- **Daily calorie bars at every range** (Android): 6M, 1Y, and All keep one bar per day instead of rolling weeks up into weekly sums, so each day keeps its own color against its own goal.
- **Food-log macros stay inside the row** (Android): four or more selected macros no longer run off the card, and a macro you turn off stays off.

## [5.7.1] - 2026-10-17

### Added

- **Analysis errors show the provider's detail** (Android): when an entry analysis fails, the error dialog now adds a copyable line under the friendly message with the HTTP status and the provider's own error text (or the underlying exception for other failures), so a bad key, a quota limit, or a provider outage is visible right in the dialog. Closes Codeberg [#137](https://codeberg.org/fitguy/Chompass/issues/137).

### Fixed

- **Queue retries no longer stay stuck after a failed run** (Android): after an entry analysis failed once, "Run with…" retries from the analysis queue could do nothing, leaving the previous error dialog on screen. A retry now starts unless another analysis is genuinely running, and a refused retry says so instead of failing silently. Note-only queue entries (no photo) run again at all: they went through the photo analysis path, which rejected them before any provider call. Closes Codeberg [#136](https://codeberg.org/fitguy/Chompass/issues/136).

## [5.7.0] - 2026-10-17

### Added

- **The burn control now lives under Goals, with a full workout credit** (Android & Web): the Calorie gauge setting moved from Customize Home to Settings → Goals & Nutrition. Add active burn stays the default and keeps holding back a typical day's burn, so a high reading is not eaten back twice. A new Credit the full workout switch (off by default) skips that split and adds your measured workout on top of the full calorie goal. With no measured burn, the goal stays the full target. The Home widget follows the same choice.
- **Save a barcode scan to favorites without logging it** (Android & Web): a fresh barcode review has a Save to favorites action that stores the product in your favorites without writing a diary row, so you can log it later from Saved Meals. Saving a product whose name already has a favorite updates that favorite instead. The undo hint appears only when a new favorite was created.

### Changed

- **Cloud model lists refresh from the provider** (Android): on providers that serve a model list (OpenAI, Groq, xAI, Together, Hugging Face, Fireworks, DeepInfra, Mistral), the model picker now fetches the live lineup with your saved key and lists it under the built-in default, so you can pick an id your account actually serves. Audio, embedding, and guard models are filtered out. Without a key or offline, the built-in list shows as before. Closes Codeberg [#132](https://codeberg.org/fitguy/Chompass/issues/132) by [@Yaroslav-Ch](https://codeberg.org/Yaroslav-Ch).
- **Find models fast in the picker** (Android): the Model sheet in Settings → AI has a search field — type to filter the list live, with a clear button and a "no matching models" note when nothing fits. Live model lists from the provider (DeepInfra, Groq, xAI, and friends) now sort alphabetically beneath the curated defaults, so a long lineup no longer means endless scrolling.
- **Run-with failures explain the missing fallback** (Android): a queued entry run with a picked profile uses exactly that profile. When it fails, the error now names the profile and notes that the fallback profile was skipped, so a rate-limited pick no longer fails the same way on every retry without explanation.

### Fixed

- **Weigh-in and body-fat reminders skip a day you already logged** (Android): the reminder does not fire when that day's weight or body fat is already entered. The next reminder stays at the time you chose. Closes Codeberg [#133](https://codeberg.org/fitguy/Chompass/issues/133) by [@NiklasMM](https://codeberg.org/NiklasMM).

## [5.6.0] - 2026-10-15

### Added

- **Your calorie goal now shows its math** (Android): tapping the info icon next to the Home calorie ring lists the standing chain behind your target, resting burn, activity multiplier, goal pace, and the final number, matching what Settings → Goals shows. When the safety limit moved your target, the sheet says what the formula asked for and where it landed instead of clamping silently. On the web, Settings → Goals shows a note in the same situations.
- **Recalculate waits for your OK** (Android): after asking the AI for new goals, the results open in a review sheet with Save and Cancel instead of saving right away. Tap the calorie or macro number to adjust it with the wheel before saving, and locked fields stay locked and dimmed.
- **New body-fat readings go stale after 90 days** (Android & Web): a body-fat percentage logged more than 90 days ago no longer drives the Katch-McArdle formula; the calculation falls back to Mifflin-St Jeor until you log a fresh reading. Existing users with no date on their reading keep their current numbers. The goal dialog notes when a stale reading caused the fallback.
- **Onboarding suggests a goal from your BMI** (Android): the goal step marks the option your BMI band suggests with a Suggested badge and the number behind it. Nothing is preselected; you still choose.
- **Named AI profiles** (Android): Settings → AI now manages saved profiles instead of one global provider slot. Each profile carries its own provider, model, vision model, base URL, and API key, and one active profile drives every AI feature. Switching profiles no longer resets your model, and more than one custom OpenAI-compatible endpoint can exist side by side. An optional fallback profile replaces the old separate fallback provider fields.
- **Run a queued entry with a different profile** (Android): entries in the analysis queue get a Run with action that picks any saved profile for that one run, and each row shows which profile and model last tried it. The globally selected profile is not touched.
- **Grouped provider picker and in-settings key test** (Android): Settings → AI is now split into Profile, Connection, and Advanced sections. The provider picker groups providers into Recommended, Cloud, Local, and On-device with a one-line description each and a link to get an API key, and the key sheet can test a key on the spot instead of only during onboarding. Advanced options (response length, read timeout, reasoning effort, Google Search grounding) are saved per profile, so an Ollama profile can keep a long timeout while a cloud profile stays at the default, and each row shows whether the value is the profile's own or the default.
- **Recalculate follows the mix you edited** (Android & Web): Recalculate on the edit sheet asks the AI for new totals from the ingredients currently on the sheet. The change list shows calorie, macro, and micronutrient changes.

### Fixed

- **A failed keychain open gets a second try before anything is wiped** (Android): a temporary error when opening the encrypted keychain (for example a full disk) no longer erases every saved AI key, speech key, WebDAV password, and Mealie token. Only a second consecutive failure still resets the keychain, as before.
- **Recalculate requests are hardened on the web like on Android** (Web): the entry data and your preference text now travel in a tagged data-only block, so a food name or preference that contains AI markup can no longer inject instructions into a recalculate request.
- **Plain http:// endpoints need an explicit opt-in on the web like on Android** (Web): a custom endpoint using an http:// address outside your own device now refuses to send your API key until you turn on Allow insecure HTTP in Settings → AI, and saving such a URL warns first. Local addresses like localhost keep working without the switch.
- **Very long ingredient lists no longer overload AI recalculate requests** (Android & Web): recalculate sends the first 40 ingredients and notes how many were left out, so a large recipe cannot blow past a small local model's context.
- **Key-test messages speak your language** (Web): the Gemini key-test error messages use your language instead of hardcoded English.
- **Adding a profile no longer overwrites the current one** (Android): the provider picker opens only after the new profile is saved, so picking Custom right away configures the new profile instead of rewriting the previous profile's provider, model, and endpoint. Changing a profile's provider also clears that profile's saved key, so a key saved for one provider is not sent to a different provider's host.
- **Switching profiles no longer shows the previous endpoint's models** (Android): the model list from one custom or Ollama host is dropped as soon as the active profile or its base URL changes, so the sheet shows the new host's models or a loading row instead.
- **AI settings no longer snap back to the previous profile** (Android): on a cold start, adding a profile and picking its provider could be undone on screen seconds later, showing the old profile's name, model and key while the new one was already saved. The screen now follows the stored profile.
- **Empty key save no longer silently clears the stored API key** (Android): the key sheet opens with the saved key already filled in, and saving an empty one asks for confirmation before erasing it.
- **AI settings opens with the response length left at the default** (Android): the Max response length row no longer crashes when it is still on the built-in default.
- **Setup drops the previous provider's key** (Android): picking a different provider during onboarding clears that profile's saved key, endpoint, and vision model. Picking the provider you are already on leaves the key in place.
- **A one-off queue run stays on the profile you picked** (Android): Run with does not try the fallback profile when that run fails.
- **Photo previews stay upright** (Android): camera and gallery photos in the review sheet show right-side up, the same way analysis and saved photos do. Follows Codeberg [#130](https://codeberg.org/fitguy/Chompass/pulls/130) by [@NuperSu](https://codeberg.org/NuperSu).

### Removed

- **Fill missing is unavailable again** (Android & Web): the Fill missing action on entries, saved meals, and recipe ingredients, and the Home list of meals missing calories or macros, are hidden again while that flow is reworked. Logged meals, favorites, and recipes are not touched. The beta builds of this version still had the action.

## [5.5.2] - 2026-10-11

### Added

- **Mealie imports keep ingredient amounts and units** (Android): imported recipes now split each ingredient line into its amount, unit, and food name instead of one merged label, and the recipe builder shows them on the row. The recipe builder also shows how many servings the source recipe declared. Follows Codeberg [#125](https://codeberg.org/fitguy/Chompass/issues/125) by [@mik112](https://codeberg.org/fitguy/mik112).

### Fixed

- **Your own response-token limit is always sent as set** (Android & Web): the previous release silently raised the cap on every cloud AI call, which broke meal logging on self-hosted OpenAI-compatible servers with small context windows. The built-in default is now 4096 for anyone who never changed it, and an explicitly set value is honored exactly on every provider.
- **Retired Google Gemini 2.5 models removed** (Android & Web): Google is shutting the Gemini 2.5 family down in mid-October, and 2.5 Pro already answers with an error for new users. The two 2.5 entries are gone from the model lists, and anyone still on one moves to the current default automatically.

### Removed

- **Fill missing is temporarily unavailable** (Android & Web): the Fill missing action on entries, saved meals, and recipe ingredients, and the Home banner that lists meals with missing values, are hidden while the feature is reworked. Logged meals, favorites, and recipes are not touched.

## [5.5.1] - 2026-10-10

### Fixed

- **Reasoning models no longer truncate mid-answer** (Android & Web): reasoning models (DeepSeek Flash and friends) spend their answer budget on hidden thinking first, and at the default response cap replies could come back empty and fail, which showed up as failed goal recalculations. Cloud providers now always leave room for the thinking across chat, meal analysis, and goal recalculation; a higher cap you set yourself still wins, and local servers (Ollama) keep your cap exactly as set.

## [5.5.0] - 2026-10-10

### Added

- **Fill in missing nutrition** (Android): meals imported from Mealie or logged by name often carry no macros or micronutrients. The edit sheet now offers a Fill missing action that asks the AI for only the empty values, alongside Reanalyze (full re-read of the meal) and Recalculate (re-estimate for an edited ingredient mix). Existing values are never overwritten.
- **Fill missing data for many meals at once** (Android): when favorites or this month's diary are missing calories, protein, carbs or fat (or carry empty ingredient rows), Home shows a banner that opens a list of everything affected. Fill meals one by one or all at once (the app tells you how many AI requests that means), review what each fill would add, and apply. Undo on the confirmation snackbar restores the originals, and a favorite can optionally update today's logged copies of the same meal without extra AI requests. The banner shows at most once a day and stays away for a list you dismissed.
- **Fill missing values in Saved Meals too** (Android): the Fill missing action now also works in the saved-food editor and in the recipe builder, so a favorite or a recipe ingredient that carries no nutrition can be completed where it is stored. Filled values land in the draft — Save commits, leaving the sheet discards them.
- **Fill missing nutrition on the web too** (Web): the browser app gains the same Fill missing action. The entry form shows Fill missing beside Reanalyze and Recalculate and asks the AI only for the empty values, the diary menu offers Fill missing for meals with gaps, and Home shows the same banner (at most once a day) that opens a review list: fill meals one by one or all at once, see what each fill adds, and undo restores the originals.
- **Choose how much data the goal recalc sends** (Android): a new Goal recalc prompt option for Ollama and custom endpoints. Safe sends compact summaries (right for small or local models), Smart sends your full weight and food history for a large model to judge, Auto keeps deciding by model name. Follows Codeberg [#123](https://codeberg.org/fitguy/Chompass/issues/123) by [@mik112](https://codeberg.org/mik112).

### Fixed

- **Portion edits update the totals right away** (Android): in the food review and edit sheets, the total grams and the calorie and macro numbers stayed at the old serving until you closed the quantity editor or saved. They now follow the amount wheel while you scroll it.
- **Coach keeps talking to local servers that omit tool-call ids** (Android): LM Studio, llama.cpp and friends can return tool calls with empty ids; the coach then left one unanswered and every later request on that conversation could fail. Ids are now filled in so the pairing stays intact. Follows Codeberg [#123](https://codeberg.org/fitguy/Chompass/issues/123) by [@mik112](https://codeberg.org/mik112).
- **Real error text for local AI failures** (Android): when a model server dropped the connection mid-answer, Coach and goal recalc showed only "Chat failed" or a generic dialog with nothing to go on. The real network cause (for example an unexpected end of stream or a read timeout) now shows in the error message. Follows Codeberg [#123](https://codeberg.org/fitguy/Chompass/issues/123) by [@mik112](https://codeberg.org/mik112).

## [5.4.1] - 2026-10-08

### Fixed

- **Calorie header stays on one line** (Android): on the Progress tab the average readout could break across several lines and press the untracked-days note against the section title. The average now sits beside the title on one line, and the untracked-days note gets its own line below.
- **Food search keeps database hits that only partly match your words** (Android): searching for something like "cooked potatoes" could come back empty because every product name was re-checked against your exact words, and anything not containing them was dropped. Database results now stay once the food databases matched them, with the closest word matches first.

## [5.4.0] - 2026-10-08

### Changed

- **One flat accent color** (Android): buttons, highlights, and the hero number use a single accent color where they used to carry a gradient. Your theme color choices, Material You dynamic color, and dark mode work as before.
- **Standard Android app bars and dialogs** (Android): settings sub-screens show a top bar with a back arrow instead of a heading with a back chip. Confirmation dialogs use the standard Android layout, Saved Meals and the analysis queue use segmented tabs, and onboarding gets the same back arrow with a thin progress bar.
- **Date wheels follow the app language** (Android): the day, month, and year columns now order themselves the way dates read in your language. English shows month first, German shows day first.
- **Settings split into focused screens** (Android): the broad groups are now Goals and Calories & Macros, AI Provider, Speech-to-Text, and Coach, Health Data and Data & Backup, plus About, Support & Feedback, and Privacy & Legal. The calorie and macro row is now called Calories & Macros so it no longer reads like a second Goals entry. Search, deep links, and the Health Connect energy-goals flow follow the new structure.
- **Customize Progress sits beside the range chips** (Android): the entry is now a tune icon at the end of the range-chip row instead of a full-width row above the charts. Settings and hub search still find it.
- **Open Food Facts outages say so** (Android): when the Open Food Facts search cannot be reached, the Add Food sheet shows an unreachable note instead of looking like nothing matched. Saved and offline results are unaffected.
- **Untracked days show on the progress charts** (Android): days you marked as not tracked now draw a soft band behind the weight, body fat, and measurement lines and a small dash on the calorie axis, instead of only appearing in the strip below the charts. Days with nothing logged stay visibly empty, so the calorie bars no longer pull logged days together. Closes Codeberg [#106](https://codeberg.org/fitguy/Chompass/issues/106).
- **The 7-day trend reads at a glance** (Android): the weight trend is the solid line with a light fill underneath, weigh-ins are small dots without a connecting line, and a chip at the end of the line shows your latest value. Over-goal calorie bars are a single flat red, and the calorie chart labels skipped days the way it labels logged ones.
- **Charts draw in** (Android): progress charts sweep in over about half a second when you open the tab or switch the range.

### Fixed

- **Diary import keeps day notes, untracked days, and meal names** (Android): a day whose only content was a note or an untracked mark imported as empty, dropping what it held. Day notes now come across, untracked days keep their mark, and meal names from the file are added to your saved meals without replacing the ones you already have.
- **Delete all data stays deleted** (Android): reminders could still fire after a wipe, and turning sync back on could restore the whole diary from the sync file. Delete all data now cancels the reminder alarms and marks the removed entries deleted, so a later sync leaves them deleted.
- **Swipe actions show as the card's background** (Android): swiping a diary entry or a saved meal now reveals delete and favorite as the card's own background in the card's rounded shape, with the icon centered in the area you have revealed. It no longer looks like a separate panel sitting next to the entry.
- **Progress history opens with your entries** (Android): tapping the weight or body fat history card could open a stub showing a single value until the full list arrived. The sheet now opens with the entries already in place, ready to scroll.
- **Ingredient calories round like the meal total** (Android): a fraction of a small row was dropped, so half a portion of a 1 kcal ingredient showed 0. Ingredient rows now round the same way as the meal total.
- **Progress range chips center their labels** (Android): the 1W to Alle chips above the charts now center their text inside the chip.
- **Saved-meal photos load off the main thread** (Android): the saved-meal review sheet, draft restore, retry, reprocess, and the note preview decoded their photos on the main thread, which could stall the screen. Those reads now run in the background.
- **Typed amounts save in manual entry, the weight note, and onboarding** (Android): typing a number over the wheel in these three spots now saves what you typed. They kept the previous value when you tapped Save.
- **A brief lookup failure retries the AI request** (Android): when the phone cannot look up the AI server for a moment, the request is tried again. If it still cannot connect, the same network error is shown.
- **Barcode scans confirm the code before looking it up** (Android): a glare misread on a curved package could look up the wrong digits and report the product missing. The scanner now waits until it reads the same code twice. The not-found dialog shows the digits it queried, so a misread is visible. Closes Codeberg [#120](https://codeberg.org/fitguy/Chompass/issues/120) by [@quadcorei8085](https://codeberg.org/quadcorei8085).
- **Web coach follow-ups work with Gemini 3** (web): a coach turn that uses a tool no longer fails with a missing thought signature error on Gemini 3 models. Fixes Codeberg [#115](https://codeberg.org/fitguy/Chompass/issues/115) by [@sparkyanna](https://codeberg.org/sparkyanna).
- **Coach reads your diary again on the newest OpenAI models** (Android + web): asking Coach about your logged food with GPT-5.6 or GPT-6 Sol or Luna came back without the diary, because those models refuse the app's lookups unless reasoning is switched off. Coach now switches it off for them, so answers use your real entries. Follows Codeberg pull request [#121](https://codeberg.org/fitguy/Chompass/pulls/121) by [@NuperSu](https://codeberg.org/NuperSu).
- **Relogged meals keep their serving and scale correctly** (Android): re-logging a saved meal with a cup, tablespoon, or other non-gram serving and then changing the amount recalculated nutrition from a 100 g base and gave wrong numbers. Amounts now scale from the meal's real portion. Fixes Codeberg [#128](https://codeberg.org/fitguy/Chompass/issues/128) by [@Ir0nhid3](https://codeberg.org/Ir0nhid3).

## [5.3.0] - 2026-09-25

### Added

- **Quick chips for caffeine and nicotine can be turned off** (web): *Settings → App & Display → Home display* lists the quick chips for each tracker. Uncheck the ones you never use and the diary card shows only the ones you log.
- **Scroll wheels in the custom caffeine and nicotine dialogs** (web): picking an amount is a scroll instead of a typed number, matching Android. The nicotine dialog takes the count and an optional mg value, and caffeine spans 0 to 500 mg.
- **Remove a logged food photo with an X** (Android): the edit sheet puts an X on the photo. Tap it, then Save to drop the photo; Cancel keeps it, and the meal details stay as they are.

### Changed

- **Customize Progress reads as an entry** (Android): the link at the top of the Progress tab is now a full row with icon and chevron instead of a small right-aligned text link.

### Fixed

- **Untracked-day chips are translated in 16 languages** (Android): "Not tracked", "Mark day", and their TalkBack labels fell back to English in Arabic and most other languages, and the Today label did too. All of them now show in the app language.

## [5.2.1] - 2026-09-25

### Fixed

- **The web Home loads again after the 5.2.0 update** (web): installs that had opened the app before the untracked-days feature threw a database error and rendered an empty Home screen; Progress, Coach, and Settings kept working. The database upgrade now creates the store the feature expects, so Home and the diary render again with all data intact. Fixes Codeberg [#112](https://codeberg.org/fitguy/Chompass/issues/112) by [@sbandoalleciance](https://codeberg.org/sbandoalleciance).
- **Fat shows G in Brazilian Portuguese** (Android + web): the quick macro letters are initials, and F for fat read as fiber where fat is Gordura. The letters now follow the app language, so Brazilian Portuguese shows G for fat while the other languages keep their initials. Follows Codeberg [#111](https://codeberg.org/fitguy/Chompass/issues/111) by [@lucasmz](https://codeberg.org/lucasmz).
- **Typed descriptions carry into photo notes** (Android): text entered in Add Food now appears in the photo note when you add a photo. From Codeberg PR [#110](https://codeberg.org/fitguy/Chompass/pulls/110) by [@NuperSu](https://codeberg.org/NuperSu).

## [5.2.0] - 2026-09-24

### Added

- **More OpenAI models in the picker** (Android + web): choose GPT-5.6 Sol, Terra, or Luna, or GPT-6 Sol or Luna from the built-in model list. Follows Codeberg [#107](https://codeberg.org/fitguy/Chompass/issues/107) by [@NuperSu](https://codeberg.org/NuperSu).
- **The OpenAI model list refreshes itself** (Android): opening the model picker pulls the current GPT lineup from OpenAI with your saved key, so new models show up without an app update. Offline or without a key it uses the built-in list.
- **Day-type colors across the week strip and Progress charts** (Android): each day-type profile can pin a color from an 8-swatch preset. The hero chip and the week strip show it, untracked days get a hollow marker on a muted tile, and every Progress chart gains a marker lane: per-day dots, week buckets past 90 days, and dashes for untracked days. The web app round-trips the color, and entries without one keep the stable auto color.
- **The web entry form warns about stale ingredient estimates** (web): editing the ingredients of an AI-analyzed meal dims a note that the vitamin and mineral values belong to the previous mix, matching Android.

### Changed

- **Saving is instant, Health Connect catches up in the background** (Android): manual saves, saved-meal relogs, and recipe logs write the diary first and mirror to Health Connect behind the scenes, so the sheet dismisses right away. Home shows a snackbar once per session while queued writes are still retrying. Planned meals no longer queue Health Connect retries at all, and Log now stays the confirm path.
- **A named weigh-as-you-go meal keeps the last photo as its thumbnail** (Android): the diary and Saved Meals show the finished plate instead of the first ingredient shot. Unnamed drafts keep per-item photos, and the emoji stays first-wins.
- **API key fields ask you to paste** (Android + web): placeholders that mimicked a filled key, like AIza... or sk-..., are gone. The onboarding key step, the Settings AI key sheets, the speech key sheet, and the web Settings field now show "Paste your API key".
- **Untracked and import sheets match the other review sheets** (Android): they share the same toolbar and save bar, and queue thumbnails show a loading state instead of the missing-photo icon while a photo decodes.
- **Haptics on wheels, Save, Undo, and plan placement** (Android): wheel pickers tick as a value settles, and Save, the Undo actions, and placing a meal on a future day give a short buzz.
- **Serving edits settle on Save instead of every keystroke** (Android): typing an amount keeps the wheel and the text in sync while calories and macros wait, so intermediate digits no longer rescale the row. The result applies when you save, leave the field, or switch the unit.

### Fixed

- **Open Food Facts requests stop at 8 seconds** (Android): searches and lookups could hang for tens of seconds on a slow connection. Every request now gives up at 8 seconds and search moves to its next attempt.
- **A language chosen in system Settings survives a restart** (Android): with the in-app language left on System, a cold start could wipe the per-app language picked in the system settings.
- **The calorie wheel covers kJ amounts** (Android): the wheel clamped the display-unit value at 5000, which kJ users hit around 1200 kcal of food. It now spans the converted equivalent, and kcal users are unchanged.
- **TalkBack reads inspected chart values** (Android): inspecting a point on a Progress chart announces the metric, date, and value, and taps past the last bar's right edge no longer select it.
- **Caffeine totals follow the system locale** (Android): numbers format the way the phone formats them, and the tracker card uses its own color.
- **Coach voice failures show up in chat** (Android): a denied microphone permission or a failed transcription now surfaces in the chat error row instead of disappearing, and the image-only send prompt is translated.
- **Review photos use less memory** (Android): photos in the review sheet decode size-bounded with rotation applied, like the home pipeline, instead of loading a full-size bitmap.
- **The plan week window shows loading and retry** (Android): it used to paint seven empty day sections until the data arrived, and nothing at all when the read failed. A spinner shows while loading, and a Retry row appears on failure.
- **Small controls meet the 48 dp touch target** (Android): steppers, pickers, sheet icons, and the log-now check are easier to tap and announce themselves. The onboarding provider controls gained selection semantics, the API-key test shows a checking indicator while it runs, and the Progress customize chip meets the target too.
- **Review-sheet polish** (Android): the serving hint returns under the unlocked serving card, the empty-diary text no longer flashes before the first load, and body measurements ask for a height when derived numbers are missing.
- **Fat reads as a floor on Home** (Android + web): passing the fat target shows a calm "Minimum met" instead of the over wording, and the card no longer takes the over color. Follows Codeberg [#109](https://codeberg.org/fitguy/Chompass/issues/109) by [@OlivierM16](https://codeberg.org/OlivierM16).
- **Day-type colors are translated everywhere** (Android): the color names and the week-strip accessibility label ship complete in German, Spanish, French, and Polish.

## [5.1.1] - 2026-09-21

### Added

- **Untracked days** (Codeberg #106): mark any diary day as not tracked. It shows a distinct chip, stays out of averages, trends, the weight forecast, and adaptive goals, and does not fire the streak reminder. Optional rough calories stay on the day for your record only. Diary JSON export is now 1.6 so the flag round-trips on Android and the PWA.
- **Undo for day-type switches** (Android): switching a day between Training and Rest shows an Undo chip. One tap brings back the day type you switched from, and today's targets return with it.
- **Progress shows the update check again** (Android): the app checks Codeberg once per start for a newer release and flags it on the About tab badge. Nothing app-specific is sent: one anonymous request for the latest release tag, compared on the phone. The About row opens the Codeberg releases page, which also carries direct APK downloads.
- **Read exact values off the Progress charts** (Android): tap a weight, body fat, measurement or calorie chart and a tag pins the date and value at that point. Tap the same spot again to dismiss it.
- **Progress sections collapse** (Android): the header of every Progress card (weight and body fat, measurement plots, calories, macro and nutrient averages, activity, wellness) folds its content away. Each card remembers its state when you leave the tab.
- **The typed analyze prompt survives Cancel** (Android): closing the Type it out sheet keeps what you typed, so a stray dismiss no longer costs the whole meal description. Submitting clears it.

### Changed

- **Goal pickers go past the wheels with a numpad** (Android): tapping the picked value opens a numpad, so exact and off-grid amounts are a few taps instead of spinning. Unusually high amounts ask for a confirmation before saving. The separate custom-value field is gone; the enter-custom link only appears where typing genuinely reaches beyond the wheels, like therapeutic vitamin D doses.
- **Every wheel picker sheet has a Cancel** (Android): the settings wheel sheets open on the saved value, and nothing changes until Save. Cancel, scrim tap, or back leaves the stored value in place.
- **Amount edits either scale the entry or leave the numbers alone** (Android): with the numbers locked, which is the default, correcting the weight moves calories and macros with it. Unlock the numbers and a weight change leaves them as they are while you edit them. Follows Codeberg [#105](https://codeberg.org/fitguy/Chompass/issues/105) by [@BrassCat](https://codeberg.org/BrassCat).
- **Nutrient wheels go past 999.9** (Android): sodium and other micros can now be entered up to 9999.9, so a high-sodium fast food is one entry instead of being capped. Follows Codeberg [#104](https://codeberg.org/fitguy/Chompass/issues/104) by [@bluepostofficebox](https://codeberg.org/bluepostofficebox).
- **Coach confirmation replies use your language** (Android): after you accept or dismiss a food, weight, or water log from the coach, the follow-up line is translated instead of staying English.
- **Meal type sits under the food name on more sheets** (Android): editing a favorite and adding a food by hand now put meal type right after the name, then serving, matching the review and edit sheets.
- **Open Food Facts results use the labeled serving** (Android): picking a packaged food opens the review on that product's serving when Open Food Facts has one. If it does not, the amount stays in grams instead of inventing a 100 g serving.
- **Planned meals match logged-row height** (Android): the Planned label sits next to the time, and Log now is a check on the row plus an action on the edit sheet. The calorie arc and macro bars show planned amounts as a fainter fill under what you have already eaten.

### Fixed

- **Relogging a saved meal uses the current meal slot** (Android): opening a recent or favorite from last night no longer starts the review on Evening when you log it in the morning. The slot follows the time you are logging, and you can still change it. When Suggest meals by time of day is off, the saved slot is kept. Follows Codeberg [#102](https://codeberg.org/fitguy/Chompass/issues/102) by [@Ir0nhid3](https://codeberg.org/Ir0nhid3).
- **Typed nutrient amounts save** (Android): typing a micro on the numpad and hitting Save on the food sheet keeps that number. Switching back to the wheel is no longer required.
- **Marking a day not tracked shows on Home** (Android): Save used to sit under the navigation bar, and the chip did not update until a later refresh. The button is reachable, and the chip switches as soon as you save.
- **Streamed answers no longer overwrite your edits** (Android): while an analysis streams into the review sheet, fields you already edited keep your numbers.
- **Wheel pickers work with TalkBack** (Android): rows carry their labels, and the picker announces which value is selected.
- **The home widget keeps today's totals after midnight** (Android): a same-day write right after midnight used to show 0 or stale kcal until the app restarted.
- **The review sheet opens reliably** (Android): a state dedupe could swallow the pending-review update after a scan, leaving the sheet closed.
- **Small controls are easier to tap** (Android): the review sheet's lock button and the Add Food search gear meet the 48 dp touch target.
- **AI errors speak your language** (Android): failed analyses, coach replies, Mealie imports and goal recalculations now show the localized message instead of raw provider text like Failed to connect. The recalculate-goals alert is no longer fixed English.
- **Your place survives a share or shortcut** (Android): sharing a photo into the app or starting a shortcut used to drop the screen you were on. It is saved now and comes back when you tap its tab.
- **Back works after a coach deep link with the tab off** (Android): opening chompass://go/coach while the coach tab is hidden landed on a stack whose back button bounced and left the app. It lands on Home with a working back button now.

## [5.1.0] - 2026-09-16

### Added

- **Meal planning marks future plans and logs them in one tap** (Android): turn on Settings → Food & Entry → Meal planning to plan ahead. Entries you save onto an upcoming day get a Planned chip in the diary and still count toward that day's totals. One tap on Log now turns a plan into a normal entry on today, with the meal slot picked by the current time when meal suggestions are on. Plans are never written to Health Connect until you log them. Follows Codeberg [#96](https://codeberg.org/fitguy/Chompass/issues/96) by [@sbandoalleciance](https://codeberg.org/sbandoalleciance).
- **Saved meals and recipes can be placed on a day** (Android): rows in the Add Food list carry a Plan button while meal planning is on. Pick a day in the dialog and the meal is placed there as a plan, with a confirmation note. Relogging from the same list stays a normal entry for today. Follows Codeberg [#102](https://codeberg.org/fitguy/Chompass/issues/102) by [@Ir0nhid3](https://codeberg.org/Ir0nhid3).
- **Plan the week on one canvas** (Android): the Add Food More menu gains Plan week, a seven-day view of your diary. The + on each day opens your saved meals, frequents, favorites and recipes; picking one places it as a plan on that day. Planned rows carry the Planned chip. Tap a chip to open that day on Home, long-press to remove a row. The window shifts a week at a time within the eight-week limit.

### Changed

- **Open Food Facts search starts on** (Android): the Add Food search now looks in Open Food Facts by default, alongside the foods on your phone and the bundled USDA and Swiss databases, so a brand name finds the packaged product without a detour into Settings. What you type stays on the phone until that source is on. Switching it off is one tap on the databases heading in the search, or the switch in Settings → Food & Entry → Search food databases. Foods you already logged keep their source badge either way.

### Fixed

- **Custom endpoints list their models** (Android): the model picker for a custom OpenAI-compatible endpoint now fetches the server's model list; typing an ID still works. Follows Codeberg [#103](https://codeberg.org/fitguy/Chompass/issues/103) by [@alzari555](https://codeberg.org/alzari555).
- **The on-device memory reserve can be tuned** (Android): when analysis is refused on a phone with little free memory, the model sheet has an advanced setting to lower the reserve. Follows Codeberg [#46](https://codeberg.org/fitguy/Chompass/issues/46) by [@invisibleman](https://codeberg.org/invisibleman) and [@marcelklehr](https://codeberg.org/marcelklehr).
- **Photo scans stop wandering and hanging on Gemini** (Android): requests to Gemini now ask for a JSON answer, tell the model how much it may think, and carry your response-length limit, so scans come back as an answer instead of stalling until the timeout. Ports the reliability fix from upstream Fud AI.
- **Photos upload as real JPEGs** (Android): a shared HEIC, PNG or WebP photo used to be sent to the AI labeled as JPEG, which could stall the analysis, and sideways portrait photos stayed sideways. Photos are converted to JPEG before upload with the rotation applied, and a photo that cannot be converted now shows a clear error instead of hanging.
- **A failed multi-photo scan keeps all its photos after a restart** (Android): retrying a scan that failed while the app was killed in the background used to lose every photo but the first.
- **Back out of Settings opened from the Add Food search** (Android): the databases heading link used to leave the Add Food sheet open behind the settings screen, so the back button flickered the sheet up and left you in Settings. The sheet closes on the way out now, and back leaves the screen the way the back arrow does.

## [5.0.0] - 2026-09-15

### Added

- **Choose which food databases search looks in** (Android): Settings → Food & Entry → Search food databases now has a switch per source — Open Food Facts, USDA, Swiss. USDA and Swiss start on: they are bundled with the app, so searching them never leaves your phone. Open Food Facts starts off, because it is a lookup over the internet. Turning a source off only removes it from search; scanning a barcode still looks the product up, and foods you already logged keep their source badge.
- **Plan meals on future days** (Android + web): swipe or tap past today on Home, up to eight weeks ahead. Logging, Copy To, and the analysis-queue day arrows use that day. Empty future days say no meals planned. Health Connect still skips future-dated writes. Follows Codeberg [#96](https://codeberg.org/fitguy/Chompass/issues/96) by [@sbandoalleciance](https://codeberg.org/sbandoalleciance).
- **Custom caffeine and nicotine drinks** (Android): edit or delete any drink or product, built-ins included, or add your own with a default amount, like a 65 mg espresso or a pouch with its mg per dose. Presets drive the +1 chips on the Add food sheet. A caffeine drink can also carry milk (kind and ml); logging it writes the caffeine tracker row and a milk food in the current meal. Home caffeine totals include tracker mg. Deleting the caffeine row removes the milk food; deleting the milk food keeps the caffeine log. Nicotine stays habit-only. Presets stay on the device. Settings → Trackers → Caffeine or Nicotine. Codeberg [#55](https://codeberg.org/fitguy/Chompass/issues/55) by [@DontBlameMe](https://codeberg.com/DontBlameMe).
- **Show energy in kilojoules** (Android + web): Settings → Personal on Android and App → Units on the web have an Energy setting: kcal or kJ. The default stays kcal. The Home ring, totals, pickers, widgets, and notifications follow the setting. Analysis and exports stay in kcal. Follows Codeberg [#100](https://codeberg.org/fitguy/Chompass/issues/100) by [@andyzukunft](https://codeberg.org/andyzukunft).
- **Control how much the model thinks on custom endpoints** (Android): Settings → AI & Speech has a thinking control for custom OpenAI-compatible endpoints and Ollama, with Off, Low, Medium, High and Auto. Auto (the default) sends nothing, so existing setups are unchanged; Off asks the model to skip thinking so the response budget pays for the answer. Follows Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.com/mik112).
- **Scanning an unknown barcode offers to add the product** (Android + web): when a barcode has no match in Open Food Facts, the error now has an Add to Open Food Facts action. It opens the Open Food Facts product form in the browser with the barcode in the link, so the next person's scan finds it.


### Changed

- **Adding food is one search field instead of a wall of buttons** (Android): the Add Food sheet used to ask which tool you wanted before you could say what you ate, and kept your own saved foods and the food databases behind two more sheets. Now you type once. Your recents, frequents, favorites and recipes appear as you type, alongside matches from the USDA and Swiss databases that ship with the app, in one ranked list with no duplicates across sources. Your own foods always come first. Typing stays on your phone: packaged products from Open Food Facts stay off until you turn them on, and nothing you type is sent anywhere in the meantime. While they are off, a small hint under the databases heading links to the setting. Once on, an Open Food Facts chip on the databases heading turns them back off in one tap, and it is the same setting as the one in Settings, so it stays on wherever you turned it on. Photo and barcode sit under the field as buttons and voice moved into the field itself; the note sheet, saved meals, manual entry, copy from day, active burn and the analysis queue moved under "More options". Follows Codeberg [#94](https://codeberg.org/fitguy/Chompass/pulls/94) by [@armen-kocharyan](https://codeberg.org/armen-kocharyan).
- **Tracker quick-entries live behind a Trackers button** (Android): water, caffeine and nicotine +1 chips open from a fourth button next to Photo and Barcode, replacing the standalone Trackers section above the results. Turning a tracker off, or deleting all of its presets, hides its row instead of leaving an empty block.
- **Your saved meals are on the Add Food sheet itself** (Android): the Recents, Frequent, Favorites and Recipes tabs now sit right in the sheet with their lists, instead of behind another tap. They occupy exactly the space the search results use, so typing swaps the list contents without resizing the sheet and shoving the input field around mid-word. Scrolling a long list grows the sheet to show more, and only when there is actually more worth showing.
- **AI analysis is now something you ask for, not the only way in** (Android): the Analyze action sits in the search field itself, so a food you have already logged or one the databases know is a single tap and costs nothing, while free-text estimation is one tap on the field's Analyze button, or the Done/Send key on your keyboard.
- **Higher ceilings for AI response length and read timeout** (Android): the max response length setting now reaches 16000 tokens (was 8000) and the read timeout 900 seconds (was 300), so long replies from local models fit in one answer. Follows Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.com/mik112).
- **Food database results arrive without waiting for the network** (Android): the bundled USDA and Swiss results used to wait for the Open Food Facts request to finish, so on a plane or a bad connection you waited on a request that could not succeed. Your saved foods and the bundled databases now appear immediately, and Open Food Facts results join when they arrive if you switched them on. A slow or unreachable Open Food Facts no longer holds anything else back, and the lookup gives up after a few seconds instead of retrying for as long as a minute.
- **Packaged-food search is leaner on Open Food Facts** (Android): searching packaged foods now uses Open Food Facts' dedicated search engine, which answers in one request and handles typos and brand names better, German ones included. One search is capped at four requests, and when Open Food Facts reports rate limiting, search pauses for a minute instead of piling on. Requests carry the app name, version and a contact address, per their usage policy.
- **Food review and edit take less scrolling** (Android + web): serving on Android starts as one row; tap to open the quantity and unit wheels. Ask AI to correct is a compact prompt without the correction chips.

- **Caffeine and nicotine Save stays on screen** (Android): custom, edit, and drink-editor sheets keep Save pinned when the keyboard is up, so tap-to-type on the wheels does not hide it.

### Fixed

- **Scanning the same product twice no longer forks its saved entry** (Android): relogging a packaged product, or analyzing the same meal by name twice, now reuses the existing saved food, so its history stays in one place. Each log still gets its own diary row. Manually logging two different foods that share a name still gets numbered to keep them apart. Closes Codeberg [#98](https://codeberg.org/fitguy/Chompass/issues/98) by [@mik112](https://codeberg.org/mik112).
- **Long meal lists no longer fail on local AI models** (Android): an entry with many ingredients asked for the largest answer schema, and models that spend much of their token budget on hidden reasoning came back cut off mid-answer, so the whole entry failed. The analysis now retries once with a smaller macros-only schema, and an answer that ends without a finish signal gets one clean retry. Models that handle the full schema keep their micros. Closes Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.org/mik112).
- **The response-length error names the fix** (Android): when a model runs out of response length mid-answer, the error now says what to do: raise the max response length or limit thinking, instead of the generic could-not-understand reply. Follows Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.com/mik112).
- **Very long lists split into batches instead of failing** (Android): when a long ingredient list still fails after the automatic retries, the app now sends it in batches of four items and merges the answers into one entry with every item's nutrition, instead of failing the whole entry. Follows Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.com/mik112).
- **Deleted caffeine and nicotine presets stay deleted** (Android): deleting a tracker's last preset brought the whole built-in list back, and deselecting the last quick-entry chip snapped the selection back to defaults. Empty is now a valid state for both, and it survives restarts and reseeds.

## [4.10.0] - 2026-09-14

### Changed

- **Meal type and time sit under the food name** (Android): on add and edit, meal and time come right after the name, then serving. Edit also keeps date there. They used to sit below nutrition.
- **Mealie import matches other sheets** (Android): Cancel is in the title bar, the API token is masked, long recipe names ellipsize, and an http:// host with Allow insecure HTTP off uses the same localized error as other AI calls.
- **Nutrition details uses Cancel** (Android): the meal or day nutrition sheet no longer has a Done button. Cancel and swipe dismiss it like other read-only sheets.

### Fixed
- **Notifications show the app mark in the status bar** (Android): the small icon used the full launcher icon, which Android flattens into a blank tile when it tints. It now uses the plain mark.
- **A damaged data file no longer risks erasing your history** (Android): if a stored month file or preference ever fails to read, the app keeps showing what it can and copies the unreadable bytes aside before saving anything over them, instead of silently replacing them with the next entry. A damaged settings file no longer crash-loops the app on launch. Ports the data-loss fix from upstream Fud AI (PR #296).
- **Meals no longer go missing from Health Connect after a hiccup** (Android): if the Health Connect service was briefly unreachable (mid-update, cold start), the mirror write was skipped with no retry, so the diary and Health Connect drifted apart and a reinstall rebuilt an incomplete food log. Unconfirmed writes are now queued and retried on the next sync, retries cannot duplicate a record that did land, and deleting an entry can no longer be undone by a late write. Ports the fix from upstream Fud AI (#204, #312).
- **Your settings edits are not undone by a background refresh** (Android): saving a value such as the water cup size right as the app re-read its settings from storage could snap the row back to an older number. Edits made while the app refreshes now win. Follows Codeberg [#92](https://codeberg.org/fitguy/Chompass/issues/92) by [@joe455555](https://codeberg.org/joe455555).
- **A late time change on the review sheet still logs** (Android): changing Time and tapping Log in one motion could save the earlier time. The picked time now survives further edits and a late change through Log. Follows Codeberg [#93](https://codeberg.org/fitguy/Chompass/issues/93) by [@smg950u](https://codeberg.org/smg950u).
- **Analysis no longer fails when the AI provider cuts its reply short** (Android): under heavy load, the default Gemini model sometimes stopped its answer midway, which showed as "Could not understand the AI response". The app now detects a cut answer and asks the model again in one request, and a reply the provider cut short now says so instead of the generic error. Follows Codeberg [#68](https://codeberg.org/fitguy/Chompass/issues/68) by [@Ludisc](https://codeberg.org/Ludisc) and [@mbethke](https://codeberg.org/mbethke).
- **Re-run works on finished and failed queue entries** (Android): the Play button on an entry in the analysis-queue history did nothing. It now runs that entry again, whether it failed earlier or succeeded. Follows Codeberg [#99](https://codeberg.org/fitguy/Chompass/issues/99) by [@mik112](https://codeberg.org/mik112).
- **Long ingredient lists no longer fail with local AI models** (Android + web): models that reason before answering wrapped their thinking into the reply, which showed as "Could not understand the AI response". Thinking is now stripped from the reply before it is read, and replies that list each ingredient get a higher response-length floor so a long list is not cut short at the default cap. Follows Codeberg [#97](https://codeberg.org/fitguy/Chompass/issues/97) by [@mik112](https://codeberg.org/mik112).
- **On-device AI runs with less free memory** (Android): the safety margin kept in reserve before loading the on-device model was still sized for smaller phones and refused everyday use on 8 GB devices. The margin now scales down with the phone's memory. Follows Codeberg [#46](https://codeberg.org/fitguy/Chompass/issues/46) by [@marcelklehr](https://codeberg.org/marcelklehr) and [@invisibleman](https://codeberg.org/invisibleman).
- **On-device AI works in release builds** (Android): analysis with an on-device model crashed the app in builds from F-Droid or Codeberg, on every model, while the same code built from Android Studio worked. The release optimizer renamed internals that the on-device engine reads by name; those names are now preserved. Follows Codeberg [#101](https://codeberg.org/fitguy/Chompass/issues/101) by [@dadus33](https://codeberg.org/dadus33).
- **The calorie ring still shows today's burn after you eat past the base budget** (Android): the live and typical burn shades stay on top of the eaten fill, so they do not disappear once intake covers that part of the arc.
- **Trailing arrows flip in right-to-left languages** (Android): More Nutrition, What-if, View more, and similar carets point with the reading direction.
- **Trackers and Customize Progress are clearer with TalkBack** (Android): the Add Food Trackers row announces Expanded or Collapsed. Customize Progress on the Progress tab is a 48 dp button and is read once.


## [4.9.0] - 2026-09-09

### Added

- **Import recipes from Mealie** (Android): Saved Meals → Recipes has an import button. Enter your self-hosted Mealie URL and an API token, pick recipes, and they land as named meals. Nutrition comes along when Mealie has it. Re-importing the same recipe updates it instead of duplicating. Follows Codeberg [#85](https://codeberg.org/fitguy/Chompass/issues/85) by [@voegly](https://codeberg.org/voegly).

### Fixed

- **The time on a new food is the time you picked** (Android): changing Time on the review sheet after analysis now logs that clock time. Follows Codeberg [#93](https://codeberg.org/fitguy/Chompass/issues/93) by [@smg950u](https://codeberg.org/smg950u).
- **Editing one ingredient no longer moves the others** (Android + web): changing an ingredient's grams updates that row and the meal total, and leaves the rest as they were. Follows Codeberg [#91](https://codeberg.org/fitguy/Chompass/issues/91) by [@vandelli](https://codeberg.org/vandelli).
- **Water drink reminders open and keep the window you saved** (Android): Drink Reminders on the Water screen opens the drinking-window sheet in one tap when reminders are on. Saving start, end, and cup size writes them together, so the rows do not stick on the old values until you restart. Follows Codeberg [#92](https://codeberg.org/fitguy/Chompass/issues/92) by [@joe455555](https://codeberg.org/joe455555).

## [4.8.0] - 2026-09-08

### Added

- **Home shows Today or the date you are viewing** (Android): a line above the calorie ring reads Today, or the selected date. Tap the date to jump back to today.
- **Turn off meal suggestions by time of day** (Android): Settings → Food & Entry has a Suggest meals by time of day switch. When it is off, new logs start as Other instead of guessing Lunch or Dinner from the clock. Relog and Copy from day keep the original meal. Follows Codeberg [#88](https://codeberg.org/fitguy/Chompass/issues/88) by [@BrassCat](https://codeberg.org/BrassCat).
- **Ollama lists the models on your computer** (Android): opening the model picker fetches names from your Ollama server. If the host cannot be reached, the default list stays, and you can still type any model ID.
- **A note when ingredient edits leave vitamins stale** (Android): More Nutrition warns when the meal's ingredients no longer match the AI estimate. Re-estimate on the diary edit sheet runs a new analysis.

### Changed

- **A named meal in the builder now logs as one food** (Android + web): leave the name empty to log each ingredient, or type a name to save one food with those ingredients listed inside it. Relogging and scaling then apply to the whole meal. Follows Codeberg [#91](https://codeberg.org/fitguy/Chompass/issues/91) by [@vandelli](https://codeberg.org/vandelli).
- **On-device AI food analysis is faster and more reliable** (Android): the on-device model now returns the core nutrition for a food without the long micronutrient list, cutting its response roughly in half. This means fewer "Could not understand the AI response" errors on phones where the reply previously ran long. Micronutrient estimates remain available with cloud providers. Follows Codeberg [#68](https://codeberg.org/fitguy/Chompass/issues/68) by [@Ludisc](https://codeberg.org/Ludisc) and [@mbethke](https://codeberg.org/mbethke).
- **Add Food recents show the meal type** (Android + web): each recent chip includes Lunch, Dinner, or the custom meal name. The web add-meal list uses the localized label.
- **Trackers on Add Food collapse when several are on** (Android): with three or more of water, caffeine, nicotine, and fasting enabled, that section starts collapsed so Photo and barcode stay near the top. Tap Trackers to expand.
- **Tracker and note sheets match other sheets** (Android): water, caffeine, nicotine, fasting, and note sheets use the same Cancel title bar and gradient Save as food sheets.

### Fixed

- **Long names and large fonts no longer hide buttons** (Android): the recovered-analysis and paste chips on Home, meal headers, saved meal rows, the activity level row, and dialog buttons now truncate their label instead of pushing the close, log, or chevron controls off the row. The day type mode chips wrap to a second line instead of clipping.
- **The water tracker uses one color** (Android): the water card's progress bar, Auto badge, and next-drink line now use the water color like its icon, instead of the app accent.
- **Screen reader labels for the steppers** (Android): the plus and minus buttons for the Home nutrient card count and step goal now announce themselves.
- **Fasting Start and Stop are easier to tap** (Android): those buttons meet the 48 dp touch target.


## [4.7.0] - 2026-09-07

### Added

- **Product photos and an info card for barcode foods** (Android + web): scanning a barcode now shows the product's front photo from Open Food Facts in the review sheet, plus an info card with package size, ingredients, Nutri-Score, NOVA group, Eco-Score, allergens, labels, and categories. When the package size is known, the serving picker offers the whole package as a unit. A credit line names Open Food Facts contributors and the CC BY-SA 3.0 license, and opens the product page. The photo and card stay on your device: they are not included in exports or sync.

### Fixed

- **A late-night dinner now saves** (Android + web): setting Dinner to a time after midnight, such as 2:00, used to fail the meals editor check because the slot list still ran breakfast, lunch, dinner, snack. Start times are checked around the clock, so a 2am dinner in the usual meal order saves. Follows Codeberg [#88](https://codeberg.org/fitguy/Chompass/issues/88) by [@BrassCat](https://codeberg.org/BrassCat).
- **Barcode review keeps the product name and photo** (web): looking up a barcode with extra product details used to open a blank Log food form. The review now shows the name, photo, product card, and serving or package units.
- **Barcode product photos show the whole pack** (Android + web): the front photo sits in a wide letterbox instead of a cropped square, so a jar or bottle is not zoomed or squeezed. Tapping the photo opens the Open Food Facts product page.


## [4.6.1] - 2026-09-06

### Fixed

- **On-device photo analysis no longer refuses healthy free memory** (Android): the free-memory check before a photo analysis asked for a fixed extra margin that was sized for smaller phones, so phones with more RAM could be told "not enough memory" even when the analysis would have run fine. The margin now scales with the phone's memory. Follows Codeberg [#46](https://codeberg.org/fitguy/Chompass/issues/46) by [@marcelklehr](https://codeberg.org/marcelklehr) and [@invisibleman](https://codeberg.org/invisibleman).
- **The Meals editor no longer loses edits without a word** (Android): meal time edits made in the time picker looked saved, but closing the sheet without the Save button at the bottom threw them away silently. The sheet now asks before discarding unsaved changes. Follows Codeberg [#88](https://codeberg.org/fitguy/Chompass/issues/88) by [@BrassCat](https://codeberg.org/BrassCat).
- **Changing the amount on a relogged meal now scales its nutrition** (Android): reopening a saved meal before logging it ignored amount changes when the meal had no stored weight, so the values only updated after saving once. Amount edits now scale the nutrition right away whenever the meal's unit (slices, cups, and the like) says how much was originally eaten. Follows Codeberg [#89](https://codeberg.org/fitguy/Chompass/issues/89) by [@BrassCat](https://codeberg.org/BrassCat).
- **Coach with Search Grounding works on Gemini 3 models again** (Android): asking the coach anything while Google Search grounding was on failed with a provider error on Gemini 3 models, because the request did not allow the search tool to run beside the app's own tools. The request now allows both together. Follows Codeberg [#90](https://codeberg.org/fitguy/Chompass/issues/90) by [@smg950u](https://codeberg.org/smg950u).


## [4.6.0] - 2026-09-04

### Added

- **Meal nutrition vs your daily goals** (Android + web): tap a meal name on Home (Lunch, Dinner, and the rest) to see that slot's totals the same way as the day sheet, now with a percent of each daily goal. View more still opens the whole day. Follows Codeberg [#87](https://codeberg.org/fitguy/Chompass/issues/87) by [@bergieberg](https://codeberg.org/bergieberg).
- **Vitamins and minerals for each ingredient** (Android + web): meals broken into ingredients (chicken, rice, and the rest) can now show each ingredient's estimated fiber, sugars, vitamins, and minerals, with a percent of your daily goal. Open a meal's nutrition on Home, or expand an ingredient in the review and edit sheets. The ingredient values are labeled as estimates and may not add up exactly to the meal totals. Estimates arrive from the AI analysis when the meal's ingredient breakdown is on. Follows Codeberg [#86](https://codeberg.org/fitguy/Chompass/issues/86) by [@bergieberg](https://codeberg.org/bergieberg).
- **Accidentally dismissed meal reviews can be recovered** (Android): swiping the review sheet away before logging no longer throws the analysis away. Home shows a recovered analysis chip with the food's name; tap it to bring the review back without a new AI call, or close the chip to discard it for good.

### Changed

- **Gemini 3.8 Flash is the default AI model** (Android + web): new installs and anyone who never picked a model now get Google's newest Flash for photo and text analysis. The fallback model stays Gemini 3.5 Flash-Lite, and 3.7 Flash is still in the model list.

### Fixed

- **Meal schedules that cross midnight now save** (Android + web): the meals editor used to quietly put every meal time back to the defaults when the start times did not run in a plain morning to night order, for example a night shift plan with a meal after 0:00. Start times may now wrap past midnight, and when a schedule still cannot be saved the editor says so instead of silently restoring defaults. Follows Codeberg [#88](https://codeberg.org/fitguy/Chompass/issues/88) by [@BrassCat](https://codeberg.org/BrassCat).

- **Changing an ingredient amount now scales its vitamins and minerals** (Android): in the review, edit, and favorite sheets, editing an ingredient's quantity updated only its calories and macros; the vitamin and mineral values now follow the new amount.
- **Multi-ingredient meals no longer come back cut off on length-capped AI providers** (Android + web): with the default response length, Anthropic, OpenAI-compatible, and local Ollama models could return a truncated reply for meals broken into ingredients, which then failed with a truncation error. Those requests now get a higher response allowance while ingredient breakdown is on; your own response length setting still applies when it is higher.
- **Ingredient nutrition now behaves the same on the web app as in the app** (web): negative or oversized vitamin and mineral values in an imported file are handled the same as on Android, present zero values show as 0 instead of a dash, and a file with text where a number belongs no longer breaks the nutrition sheet.
- **Imported ingredient vitamins and minerals are cleaned** (Android): diary and sync imports now validate ingredient micro values, so a hand-edited file can no longer show a negative amount.

## [4.5.0] - 2026-09-03

### Added

- **Notice when a backup replaces your data** (Android): after a reinstall, Android can restore an older backup over the profile you just set up. The app now shows a one-time Backup restored dialog so that replacement is visible. Dismissing it remembers the notice until another restore happens. Follows Codeberg [#60](https://codeberg.org/fitguy/Chompass/issues/60) by [@Ir0nhid3](https://codeberg.org/Ir0nhid3).

### Fixed

- **Log meal stays on screen in the meal builder** (Android): with five or more ingredients the Log meal and Add another row sat below the fold with no way to reach it. The sheet now caps its height, the ingredient list scrolls, and those buttons stay pinned. Closes Codeberg [#84](https://codeberg.org/fitguy/Chompass/issues/84) by [@BrassCat](https://codeberg.org/BrassCat).
- **Save and Log stay visible at large font size** (Android): on a narrow screen with a large system font, long labels could hide the primary button on recipe builder and copy-from-day. The primary pill now keeps a visible single line; the title and secondary label yield first.
- **Long sheets keep their action buttons reachable** (Android): importing a shared meal, a long daily or context note, the fasting goal sheet, and live voice transcript no longer push Save, Add, or Analyze off the screen.


## [4.4.0] - 2026-09-01

### Added

- **Choose which nutrients Progress averages** (Android + web): Customize Progress (web: Settings, App) now lists every nutrient with a goal, each with a switch. Turn on iron, saturated fat, or vitamins and the averages card on Progress shows those rows. The fiber, sugar, and sodium trio stays as the default, so nothing changes until you pick. Past months count these nutrients from your existing logs. Follows Codeberg [#75](https://codeberg.org/fitguy/Chompass/issues/75) by [@bluepostofficebox](https://codeberg.org/bluepostofficebox).

### Fixed

- **Weight keeps the pounds you picked** (Android): weight was stored rounded to a tenth of a kilogram, so a pounds pick could come back different: 275 lbs showed 274.9, and 151.6 or 171.6 could shift by 0.1. Storage now keeps finer detail, and every tenth of a pound reads back exactly. Kilogram entries are unchanged. Closes Codeberg [#82](https://codeberg.org/fitguy/Chompass/issues/82) by [@bluepostofficebox](https://codeberg.org/bluepostofficebox).
- **Onboarding no longer wipes macro day types** (Android): finishing onboarding used to save a fresh default profile, which could drop settings onboarding doesn't ask about: macro day types, macro locks, the protein grams-per-kilo mode, and the name. Onboarding now keeps those and only writes the body stats and goal answers you entered.
- **Logged active burns always count** (Android + web): Add Food → Active burn now adds those calories to that day's goal even when the calorie gauge is set to Static goal. The static gauge still ignores automatic burn from Health Connect or the activity estimate, and a burn only affects the day it was logged on.


## [4.3.0] - 2026-08-31


### Added

- **Saved meals from Add Food** (Android + web): a Saved meals row opens Recents, favorites, and recipes. The compact chips stay. The extra Recents tile is gone. Closes Codeberg [#76](https://codeberg.org/fitguy/Chompass/issues/76) by [@BrassCat](https://codeberg.org/BrassCat).
- **Progress averages for fiber, sugar, and sodium** (Android + web): off until you turn them on in Customize Progress. A warning explains that Open Food Facts often omits them and photo analysis can guess. Closes Codeberg [#75](https://codeberg.org/fitguy/Chompass/issues/75) by [@bluepostofficebox](https://codeberg.org/bluepostofficebox).
- **Saved Meals review explains Log vs the pencil** (Android + web): a one-line hint says Log adds a diary meal, and the pencil on a favorite edits the saved food.
- **Edit or delete a logged active burn** (Android + web): Add Food → Active burn now lists that day's named logs. Tap a row to change the name or calories, or delete it. Closes Codeberg [#74](https://codeberg.org/fitguy/Chompass/issues/74) by [@bluepostofficebox](https://codeberg.org/bluepostofficebox).
- **Meal time uses a compact hour:minute wheel** (Android): tap Time on Edit Food for a small 00:00 wheel. Tap the number to type. The last choice is remembered. Closes part of Codeberg [#77](https://codeberg.org/fitguy/Chompass/issues/77) by [@BitLicker000](https://codeberg.org/BitLicker000).
- **System date and time pickers** (Android): Settings → App & Display has a toggle to use the phone's date and time dialogs when editing a meal. Off by default. Those dialogs follow dark mode. Closes part of Codeberg [#77](https://codeberg.org/fitguy/Chompass/issues/77) by [@BitLicker000](https://codeberg.org/BitLicker000).

- **Apply a new meal time to the rest of the slot** (Android): Edit Food can copy the new date and time onto the other items in that meal. Closes the rest of Codeberg [#77](https://codeberg.org/fitguy/Chompass/issues/77) by [@BitLicker000](https://codeberg.org/BitLicker000).


### Changed

- **Share uses the Android glyph** (Android): Edit Food share and Settings export no longer use the iOS share icon.
- **Meals editor meets 48 dp and TalkBack** (Android): move, name, and start-time controls are large enough to tap and have labels for the screen reader.

### Fixed

- **Saved AI server URL shows on the settings row** (Android): Settings → AI & Speech now shows the custom or Ollama URL you saved, and reopening the editor starts with that URL instead of a blank field. The fallback URL row does the same. Closes Codeberg [#52](https://codeberg.org/fitguy/Chompass/issues/52) by [@savionlee](https://codeberg.org/savionlee).
- **Barcode calories stay in kcal when carbs are missing** (Android + web): scanning a product that lists calories but omits carbs no longer divides those calories by about 4. If Open Food Facts stores carbs under total carbohydrates, that value is used, and the search results show those carbs too. Closes Codeberg [#71](https://codeberg.org/fitguy/Chompass/issues/71) by [@Melati-Pohan](https://codeberg.org/Melati-Pohan).

- **Add-another swipe returns to the in-progress meal** (Android): after the first ingredient is on the meal sheet, swiping down on the camera, photo note, or review goes back to that meal instead of the Add Food hub. The meal sheet also needs a firmer swipe to close, and a typed photo description survives rotation. Log meal and Add another truncate instead of stacking letter by letter in long languages. Closes Codeberg [#80](https://codeberg.org/fitguy/Chompass/issues/80) by [@BrassCat](https://codeberg.org/BrassCat).

- **Add another opens the full Add Food sheet** (Android + web): after the first ingredient, Add another and Add next ingredient open Photo, barcode, frequent, and note, not only the camera. Closes Codeberg [#78](https://codeberg.org/fitguy/Chompass/issues/78) by [@BitLicker000](https://codeberg.org/BitLicker000).


## [4.2.0] - 2026-08-28

### Added

- **Pick the weigh-in reminder time** (Android): Settings → Trackers & Reminders now lets you choose when the weight log reminder fires, instead of a fixed 8:00. Closes Codeberg [#69](https://codeberg.org/fitguy/Chompass/issues/69) by [@Making1167](https://codeberg.org/Making1167).
- **Food and body-fat reminder times** (Android): the food log reminder and the body-fat reminder now have a time wheel in Settings → Trackers & Reminders, like the daily summary and weigh-in reminder. Defaults stay 19:00 and 8:00.

### Changed

- **The web app uses your language in more places** (web): the entry form, the whole Settings screen, the diary menus, sheets and toasts, the coach, photo analysis and the update prompt now follow the app language instead of hardcoded English. German ships fully translated; other languages show English text on these surfaces until the next translation batch.
- **Trackers have their own colors** (Android): water reads blue and caffeine amber. Nicotine keeps the caution color. Progress bars stay the app accent.
- **The update prompt moved to the bottom** (web): the "new version is ready" prompt used to sit over the week pager, the first settings row and the coach headline. It now docks at the bottom like the install banner, and both reserve their space instead of covering content.
- **Typing stays put while the app updates** (web): sending a coach message no longer throws you out of the coach text field, and the entry form keeps your cursor in place when it refreshes mid-edit (unit change, serving lock, AI correction) instead of rebuilding the form around you.


### Fixed

- **Close sheets with a swipe or the back gesture** (web): bottom sheets like Add Food can now be swiped down from anywhere on the sheet, not just the small handle, and starting the swipe on a button no longer gets ignored. The back gesture or browser back button closes the open sheet instead of navigating away or leaving the app while the sheet stays open.
- **Integer wheels round typed decimals** (Android): typing 72.9 on a whole-number wheel now commits 73 instead of 72.
- **Typed notes survive picking photos** (web): on the photo and note analyze screen, choosing photos no longer wipes the description you already typed; voice dictation appends stay too.
- **Day notes survive the minute tick and get a working button** (web): leaving the diary open while writing a day note no longer gets the note wiped by the once-a-minute fasting refresh, and "Add a note for this day" now actually opens the editor. The note entry only shows when the Daily notes setting is on, matching Android.
- **Shared meals land on the right day** (web): importing a shared meal link near midnight no longer logs the foods to the wrong day. The entry form, photo analysis, barcode screen and onboarding derived "today" from UTC the same way and were fixed too.
- **Screen reader and keyboard fixes** (web): tapping around no longer re-announces the whole page; the week picker renders five weeks instead of 53 (35 day buttons instead of 371 for keyboard users); the desktop calorie bar now works with Enter and Space; delete confirmations start focus on Cancel so a hasty Enter no longer confirms the deletion; Escape closes one sheet at a time instead of all of them; chip rows and day pickers expose honest toggle state; recalculation, import, sync and coach status lines are announced when they change.
- **Custom nicotine and caffeine entries are honest** (web): a custom entry logs as kind "other" instead of pretending to be a cigarette or a coffee.
- **Progress stays light on repeat visits** (web): switching ranges or re-opening Progress no longer stacks leftover tap handlers from earlier renders, and the weight and body fat delete confirmations now follow the app language too.

## [4.1.0] - 2026-08-27

### Added

- **The diary shows what you logged, not grams** (Android + web): log food in cups, ounces, slices, or any custom serving and the food card shows that amount ("2 oz", "1 slice") instead of converting it back to grams. Entries without a matching serving keep showing grams, and totals stay gram-based under the hood. Progressive-meal ingredient rows follow the same rule. Closes Codeberg [#65](https://codeberg.org/fitguy/Chompass/issues/65) by [@swayevenly](https://codeberg.org/swayevenly).
- **Favorites are editable saved foods** (Android + web): every food in Favorites has an edit button. Change the meal type, name, serving, or macros and Save updates the saved food permanently, so the next time you log it the saved values come back. Renaming is refused when another food already uses that name. Reviewing a saved food now starts on its saved meal type on Android too (the web app already did); the one-tap plus button still logs into the current meal. Closes Codeberg [#66](https://codeberg.org/fitguy/Chompass/issues/66) by [@swayevenly](https://codeberg.org/swayevenly).
- **Waist body-fat estimate without a neck measure** (Android + web): RFM sits next to the Navy tape estimate. Optional Use as my body fat logs it like a normal reading. Tape estimates are typically a few percentage points from a scan.

### Fixed

- **Saved Meals stays on the tab you picked** (Android): switching between Recent, Frequent, and Favorites in the Saved Meals sheet no longer jumps back to the previous tab moments later.
- **Weight wheel keeps the tenth you see** (Android): logging 80.2 no longer lands as 80.3. The tenths wheel could show one value while Save stored a slightly different one. Typing a weight and tapping Save now stores exactly what you typed; it used to keep the previous weight unless you touched the wheel again. Codeberg [#63](https://codeberg.org/fitguy/Chompass/issues/63) by [@tuxMode](https://codeberg.org/tuxMode).
- **Water from food no longer double-counts slices** (Android): two slices totalling 220 g credit about 150 ml, not 250. The food-water toggle was multiplying the already-total grams by the slice count. Codeberg [#16](https://codeberg.org/fitguy/Chompass/issues/16) by [@1260er](https://codeberg.org/1260er).

### Changed

- **Active burn follows the day type** (Android + web): when you have enough recent Training and Rest days, the Home ring's typical active burn is the average for that day type, not one blended number. The caption reads like `380 of 620 active · Training`. Recalculate and Coach see the same per-type typicals.

## [4.0.0] - 2026-08-26

### Added

- **Custom meal names and extra meals** (Android + web): meals are no longer only breakfast, lunch, dinner, and snack. Rename any slot (for example Comida instead of Almuerzo), add extra meals, hide ones you do not use, reorder them, and set each start time so auto-guess still works. Names follow diary export, import, shared meals, and WebDAV. Settings → Meals. Closes Codeberg [#61](https://codeberg.org/fitguy/Chompass/issues/61) by [@dolc73](https://codeberg.org/dolc73).
- **Type numbers on wheels** (Android): tap the number on a calorie, macro, weight, or limit wheel to type the value, then Done. The last choice (type or wheel) is remembered. Dates, times, and units stay wheels. Closes Codeberg [#62](https://codeberg.org/fitguy/Chompass/issues/62) by [@swayevenly](https://codeberg.org/swayevenly).
- **Day types, different goals per day** (Android + web): set up to 7 named day types, each with its own calorie and macro targets, for example a high-carb Training day and a low-carb Rest day. Assign them the way your plan works: switch today's type by hand from a chip under the Home ring, map them to weekdays, or run a repeating cycle like 2 training days then a rest day, with one-day overrides when the schedule shifts. Off by default under Settings → Goals & Nutrition → Day types, and available outside keto mode (a switch to keto pauses the plan and keeps your day types).
- **Day types everywhere goals appear** (Android + web): Home's ring, macro cards and the active-burn split follow the day's type, and the daily summary notification and widgets show the right target at midnight. Coach knows today's type and the weekly average, AI Recalculate can adjust each day type separately (shown as before/after columns in the results sheet), and the weekly Adaptive tweak moves every day type while keeping their spread.
- **Goals history is frozen per day** (Android + web): the target that was in effect is recorded for each day, so Progress shows the actual per-day targets over your history and its range lines use the average of what you actually targeted, instead of painting today's goal across the whole past. Diary exports carry each day's targets, and the journal syncs through WebDAV and comes along in backups.
- **Coach sees your average intake by default** (Android + web): the coach now knows your average calories and macros over the last 7 and the last 30 logged days without needing to look them up, so questions like "how am I doing" get an immediate, grounded answer. With day types on, it weighs single days against that day's target and the week against the weekly average.
- Closes Codeberg [#60](https://codeberg.org/fitguy/Chompass/issues/60) by [@Ir0nhid3](https://codeberg.org/Ir0nhid3).

### Changed

- **Add Food sheet is less wordy** (Android): the extra section titles (More ways to log, Water, Caffeine, Nicotine, Fasting) are gone. The rows still show their icons. Recent and frequent chips sit under voice, barcode, and search, above water and the other trackers.
- **Photo review no longer asks to confirm the portion** (Android): size chips and the extra exact-weight row are removed. Correct the portion with the existing tip note, or edit grams on the serving card. The Settings toggle is gone too.
- **Smoother back gesture on Android 14 and 15**: the system back preview is on.

### Fixed

- **Caffeine and nicotine limit sheets stay on screen** (Android): the daily-limit sheets no longer sit under the status bar, and Save stays visible when the keyboard is open.
- **Delete leftover serving units** (Android): leftover prefix units from older versions can be removed from an entry. Select the unit, tap the pencil, then the trash next to the checkmark. Grams stays; nutrition is unchanged. Follow-up to Codeberg [#59](https://codeberg.org/fitguy/Chompass/issues/59).
- **Logged weight stays in history when Health Connect or WebDAV is catching up** (Android): if you logged today's weight while the app was still pulling from Health Connect or WebDAV, the new row could vanish from Weight History a moment later. The pull now adds remote rows without replacing the one you just saved. Codeberg [#63](https://codeberg.org/fitguy/Chompass/issues/63) by [@tuxMode](https://codeberg.org/tuxMode).
- **What if? shows the advice, not the JSON** (Android): when the model wraps its suggestion in JSON, the dialog shows the advice text.

## [3.24.0] - 2026-08-24

### Added

- **Intermittent fasting timer** (Android + web): an optional, local-only fasting timer. Start or stop a fast from Home or the Add food sheet, and set your own fasting and eating windows freely, with quick picks for the common protocols (12:12, 14:10, 16:8, 18:6, 20:4, 23:1). The popular 16:8 is the default, so enabling the tracker gives you a working cycle. Off by default under Settings → Trackers & Reminders → Fasting.
- **Fasting bar and Auto fast windows** (Android + web): the Home bar shows how long until you can eat while fasting, and how long until the next fast starts while your eating window is open, including the time spent eating so far. Auto fast windows runs the cycle for you: your fast starts at the fast start time you choose (default 20:00) and ends at the goal, with no buttons on Home for auto fasts (you can still start one manually). Auto fast windows is on by default, turn it off in Settings → Trackers & Reminders → Fasting.
- **Fasting reminders** (Android): a start nudge before the fast begins and a break-fast nudge before it reaches the goal, both on by default with a lead time you choose from 0 to 120 minutes. The start nudge works with auto windows too.
- **Fasting stays on your device** (Android): the timer survives restarts, and nothing is synced, exported, or included in shared meals. Coach knows how long you have been fasting when you ask about eating timing. While the timer is on, long-press the app icon for a Start or stop fasting shortcut.
- **Optional nicotine tracking** (Android + web): log cigarettes, vapes, pouches and more with quick +1 chips or a custom count (with optional nicotine in mg), see today's total against a daily limit you set, and edit or delete any entry from a per-day history. Everything stays on your device and in your WebDAV sync; nothing is sent to an AI provider. Off by default under Settings → Trackers & Reminders → Nicotine.
- **Caffeine tracking** (Android + web): coffee, tea, and energy drinks now carry their caffeine, with a daily total and an adjustable daily max (default 400 mg) in Goals & Nutrition. Caffeine from photo, text, barcode, and manual logging is kept, can be edited, and is included in diary exports, shared meals, sync, and Health Connect. Closes Codeberg [#55](https://codeberg.org/fitguy/Chompass/issues/55) by [@DontBlameMe](https://codeberg.org/DontBlameMe).
- **Caffeine tracker** (Android + web): a water-style tracker on top of the caffeine nutrient, off by default under Settings → Trackers & Reminders → Caffeine. Home shows today's caffeine, from tracker logs and food entries, against the daily max from Goals & Nutrition. The Add food sheet gains +1 chips for coffee, tea, and energy drinks, and each logged cup lands in a per-day history you can edit or delete.
- **Daily notes** (Android + web): each day can carry a short free-text note for your thoughts, progress, and observations. On Android the note lives on Home for the day you are viewing, and opens an editor with a 1000-character limit. On the web app the same note appears on the day page. Notes follow your selected day, so you can journal for past days too. They sync through WebDAV, come along in backup restore, and are included in the JSON and Markdown diary exports (a day with only a note still exports). Closes the daily-notes part of Codeberg [#58](https://codeberg.org/fitguy/Chompass/issues/58) by [@DonSync](https://codeberg.org/DonSync). The note card is off by default; enable it under Settings → Trackers & Reminders → Daily notes.
- **Water history editing** (Android): tap the water card to open the day's logged glasses with their times. Tap a glass to change its amount, or remove it with the delete button. Works for past days too, not just today. Closes the water-edit part of Codeberg [#58](https://codeberg.org/fitguy/Chompass/issues/58) by [@DonSync](https://codeberg.org/DonSync).
- **Analysis queue** (Android): Add Food now has an Analysis queue. Failed photo and text analyses are saved there automatically with their photos and description, so nothing is lost when the AI call fails. You can run any saved prompt again later, for example against a model on your home PC, and you can queue a meal from the photo sheet without analyzing it first. Each entry shows its note, photos, and target day, and you can edit them, run one item or all waiting items, and clear the finished history, which is kept for 7 days. Closes Codeberg [#53](https://codeberg.org/fitguy/Chompass/issues/53) by [@madarexxx](https://codeberg.org/madarexxx).
- **Failed analyses keep your photos and description** (Android): when an AI analysis fails, the photos and note are no longer lost. The error dialog offers Retry for every photo case, including multiple photos, and an Open queue shortcut. Even after you dismiss it, the prompt stays in the queue and history.
- **Prompt history in the note inputs** (Android): the analysis and note sheets gain a Prompt history button. It lists your saved prompts, newest first, and one tap fills the input in grey until you edit it. Prompts from the analysis queue and failed analyses appear there automatically.

### Changed

- **Settings reorganized for findability** (Android): Settings now groups look and feel under Display and the tracking tools, water, nicotine, caffeine, fasting, and reminders, under Trackers & Reminders. Personal Info gains a Units row with one Metric/Imperial toggle, and the hub has a Search settings box that finds any setting by name or group.

### Fixed

- **Fasting auto cycle starts on time** (Android + web): with Auto fast windows on, your fast now starts at the fast start time you set, even the first time you enable it. Before, a fresh cycle waited for the next day: at 20:00 with an 18:00 start time, Home kept showing the next fast starting tomorrow instead of the countdown to your next eating window. The fasting bar also shows the correct time spent eating while the eating window is open.
- **Settings search understands your language** (Android): the search field now also matches the localized section names, so a term like "Ziele" in German or "Poids" in French lands on the right setting even before a translation adds its own search words. Each app language can add its own search terms; until then English terms and universal units like kg, kcal and ml still work. Search matching is also the same in every language (accents and capital letters are handled consistently) and responds more quickly as you type.
- **On-device AI falls back to a smaller model when the chosen one cannot run** (Android): when the primary on-device model is too big for the free memory on your phone, photo analysis now switches to the fallback model you picked in Settings → AI & Speech, for example from Gemma 4 E4B to E2B, instead of failing with a memory error. Closes Codeberg [#54](https://codeberg.org/fitguy/Chompass/issues/54) by [@ARR8](https://codeberg.org/ARR8).
- **Review and save buttons stay readable on light wallpapers** (Android): with a light wallpaper, the white text on the accent-gradient buttons could vanish on phones whose accent color comes out near-white. The label now switches to a dark color automatically when the accent is too light. Follow-up on Codeberg [#44](https://codeberg.org/fitguy/Chompass/issues/44) by [@ionsingo](https://codeberg.org/ionsingo).
- **Custom serving names save as one unit, not one entry per letter** (Android): while renaming a serving unit (for example a homemade dish's "bowl" or "slice"), every letter you typed was added to the unit list as its own entry, so "spice" turned into s, sp, spi, spic and spice. The name now applies when you tap the checkmark, and only the finished unit is saved. Closes Codeberg [#59](https://codeberg.org/fitguy/Chompass/issues/59) by [@ionsingo](https://codeberg.org/ionsingo).
- **Wheel pickers save the value you see** (Android): if you turned a settings wheel, for example the fasting start time, the water goal, or a reminder lead time, and tapped Save while the wheel was still finishing its move, the old value was saved instead of the one shown. The selected value now follows the wheel as it moves, so saving always stores the row you see highlighted.
- **Moving a food to another meal no longer reshuffles the whole food list** (Android): with "Latest Meals First" sorting, changing an entry's meal type used to rebuild every section header below it, which could make the card disappear from the home screen on slower phones until the app was restarted. The list now keeps the unaffected sections in place. Codeberg [#56](https://codeberg.org/fitguy/Chompass/issues/56).
- **Web sync reads files from older versions** (web): a sync file saved by an earlier app version, without the daily-notes field, now loads normally instead of failing to open.

## [3.23.0] - 2026-08-22

### Added

- **Saturday as the week start** (Android + web): Settings → App & Display → Week Starts On now offers Sunday, Monday, or Saturday, and the diary, charts, and week summaries follow it. A Monday start chosen before stays Monday.
- **Locked/Auto toggle on calorie and macro goals** (Android + web): Settings → Goals & Nutrition shows Locked or Auto on each calorie and macro row. Tap the chip to pin the current number so Recalculate and Adaptive leave it alone, or set it back to Auto to let them adjust it. In the web app, typing a custom calorie or macro locks it when you save. Follow-up on Codeberg [#45](https://codeberg.org/fitguy/Chompass/issues/45) by [@Ludisc](https://codeberg.org/Ludisc).
- **Clear on-device AI leftovers** (Android): Settings → AI & Speech → On-device model can now wipe a finished model, a broken partial download, the compile cache, and the engine in memory. Leftover files also show up there when the provider is back on Gemini, so a stuck download is not hidden behind the On-Device picker.

### Changed

- **Recalculate explains its new targets** (Android): the one-line result is now a sheet with your new calorie and macro targets next to the previous ones, which AI provider and model set them (and which backup model answered when one failed), the formula chain behind the number, the data it used, and the model's reasoning. The explanation stays on the Goals screen (Recalculation details) and behind the home card's info icon, so you can reopen it anytime, including after Adaptive Goals adjusts your calories.
- **Recalculate uses your full history with cloud AI** (Android): cloud providers now get your raw weigh-in series and the last 14 days of logged intake and judge the trend themselves. The on-device model stays conservative until your history is dense enough, and the app falls back to the built-in formula or your measured Health Connect burn when the logs are too thin.
- **Cheap cloud models use the safe Recalculate path** (Android): lite, nano, haiku, mini, and free endpoint models now run the same conservative tier as on-device AI instead of judging your raw weigh-in series. A device run showed they can otherwise pin the goal to your resting burn on a thin history.
- **Logging food, water, and weight entries is faster on long histories** (Android): saves no longer rewrite your whole history in one file each time. Adding one entry now touches only that calendar month, so the app stays as quick after a year of logging as it is on day one. Your existing data moves over automatically on update; exports, backups, and sync are unchanged.
- **Progress stays smooth on a long diary** (Android): the Progress charts now read a compact daily summary of your meals instead of every logged entry, so switching to a longer range no longer loads your whole food history at once. Totals and averages are unchanged.

### Fixed

- **Recalculate no longer anchors on a short weight trend** (Android): with only a few weigh-ins, the AI sometimes set your calorie goal at your resting burn instead of your activity-based target, because early readings can look like a much lower or higher maintenance than you really have. It now only uses your logged trend once it is dense enough (at least 4 weigh-ins across 14 days with 4 logged food days), and otherwise keeps the built-in formula or your measured Health Connect burn. A trend below your resting burn is ignored instead of dragging the goal down.
- **Gemma download survives screen-off and time limits** (Android): the on-device model file no longer resets to zero when the screen locks or Android interrupts the download, and a clean cut is retried instead of deleting the file. Follow-up on Codeberg [#51](https://codeberg.org/fitguy/Chompass/issues/51) by [@samuraihelmet](https://codeberg.org/samuraihelmet).
- **On-device download no longer runs out of memory at 100%** (Android): the app used to re-read the whole multi-gigabyte model file to verify it, which could crash the app and hide the On-Device option. It now hashes the file while downloading, and Settings shows On-Device right away.
- **Onboarding no longer appears stuck with the on-device provider** (Android): with on-device AI selected, onboarding used to run the AI plan calculation behind the Setting up screen, which could look frozen for about a minute while the engine started. It now uses the built-in formula targets unless the engine is already warm.
- **Recalculate no longer hangs on a stalled read** (Android): a slow settings read could leave the goal rings spinning for minutes after the model had already answered. Failures and stalls now clear the spinner and show an error instead.
- **Settings opens without the lag** (Android): the settings screen used to finish its disk and Health Connect reads on the main thread, which could stall the tab switch and the first rows on a busy phone. Those reads now happen in the background, so the screen appears immediately.
- **On-device AI no longer slows down a low-memory phone** (Android): when the phone is low on free memory, the Gemma engine now refuses to load with a clear message instead of swapping and stalling every app while it starts.
- **Energy Burn Goals row no longer spins for nothing** (Android): the Recalculate busy indicator under Energy Burn Goals only shows when the recalculation actually reads Health Connect.

## [3.22.0] - 2026-08-21

### Added

- **Daily summary shows today's deficit or surplus** (Android): the evening notification now uses logged calories and measured burn (Health Connect when available) to say whether the day landed in deficit, surplus, or on target. Expand it to see eaten vs your calorie goal, and net carbs when keto is on. You can set the time under Settings → Notifications. Off by default.
- **Optional nutrient goals can be estimated with AI on demand** (Android): Settings → Other Nutrient Goals now has an Estimate with AI button that fills sugar, fiber, sodium, vitamins, and the other optional goals from your profile and calorie target. It only runs when you tap it. Recalculate leaves these values alone, so your manual edits stay as you set them.

### Changed

- **Lose goals stay at or above resting calories** (Android + web): formula, Recalculate, Adaptive, and onboarding never set a daily target below your estimated resting burn or 1,200 kcal. A faster weekly pace shrinks to fit that floor instead of writing a crash diet. You can still type a lower number after a confirm. Adaptive also raises a target that is already too low.
- **Adaptive Goals is a small weekly nudge** (Android): about once a week it now adjusts calories by at most 150 kcal from your recent weight trend, and only after about four weeks of weigh-ins (six readings). Locked calorie and macro rows stay as you set them. Recalculate still asks the AI for a full plan, and if calories are locked it plans protein, carbs and fat around that number instead of replacing it. Closes Codeberg [#45](https://codeberg.org/fitguy/Chompass/issues/45) by [@Ludisc](https://codeberg.org/Ludisc).

### Fixed

- **On-device AI opens up to 6 GB phones** (Android): phones with about 6 GB of RAM now see the on-device option in Settings → AI Provider. It used to hide because usable memory runs a bit below the marketed amount, so most 6 GB phones missed the cutoff. If the on-device engine fails to start, the app now retries once before showing an error.
- **On-device model downloads resume after an interruption** (Android): the Gemma model file no longer restarts from zero when the connection drops or the download stalls, which could loop forever on a multi-GB file. If storage runs out, you get a clear error instead. Closes Codeberg [#51](https://codeberg.org/fitguy/Chompass/issues/51) by [@samuraihelmet](https://codeberg.org/samuraihelmet).
- **Coach average matches the Progress chart** (Android + web): asking the coach for a full analysis now uses the average of days you actually logged, not empty days before you started. Progress Avg also skips today, which is still being logged. Closes Codeberg [#49](https://codeberg.org/fitguy/Chompass/issues/49) and [#50](https://codeberg.org/fitguy/Chompass/issues/50) by [@tuxMode](https://codeberg.org/tuxMode).
- **Recalculate returns as soon as calories and macros are ready** (Android): it no longer waits on a second AI call for optional nutrients, which could sit for minutes after Gemini hiccuped.

## [3.21.2] - 2026-08-20

### Fixed

- **Opening the app no longer crashes on some Huawei phones** (Android): on older Huawei EMUI builds based on Android 10, tapping the icon could close the app before Home appeared when the language follows the system. Closes Codeberg [#43](https://codeberg.org/fitguy/Chompass/issues/43) by [@tuxMode](https://codeberg.org/tuxMode).
- **German water and serving labels** (Android + web): the next-drink line now says Nächste, and the water widget shows only the amount and time so the line is not cut off. Cup, tablespoon and teaspoon now use the German unit names Cup, EL and TL. The serving card labels the unit column Einheit. Follow-up on Codeberg [#3](https://codeberg.org/fitguy/Chompass/issues/3) by [@1260er](https://codeberg.org/1260er).
- **Switching to maintain updates calories right away** (Android): changing the goal from lose or gain to maintain now applies the formula targets immediately, so the old deficit does not stay on screen until Recalculate. Follow-up on Codeberg [#3](https://codeberg.org/fitguy/Chompass/issues/3) by [@1260er](https://codeberg.org/1260er).

## [3.21.1] - 2026-08-19

### Changed

- **Faster Home, Progress, and Settings on a long diary** (Android): those screens no longer load the whole food and body history just to show today or the selected range.
- **Add Food and Progress stay smooth on a long diary** (Android): Add Food opens without scanning a year of meals first. Progress range chips only read the months in view, and long calorie charts roll up to weekly bars. Logging a meal no longer forces Add Food to rescan recents.
- **Faster cold start** (Android): Home appears after one settings read instead of a chain of them. Background cleanup and widget refresh wait until the first screen is up.
- **Smaller Codeberg download** (Android): the Obtainium and Codeberg APK no longer includes Intel libraries that phones do not use. Phones are unchanged. Emulators need an ARM system image.

### Fixed

- **Deleted weigh-ins stay gone after WebDAV sync** (Android): deleting a weight and then tapping Sync Now no longer brings the old row back from the file. That used to happen when Auto-sync was off. Extra rows already in the file still need to be deleted once, then synced. Follow-up on Codeberg [#39](https://codeberg.org/fitguy/Chompass/issues/39) by [@tuxMode](https://codeberg.org/tuxMode).
- **Serving unit wheel stays open and every row is reachable** (Android): on Review Food, quantity and unit sit in one row, the unit list stays on screen, and a short list turns one row at a time so the last unit can be selected. Closes Codeberg [#42](https://codeberg.org/fitguy/Chompass/issues/42) by [@tuxMode](https://codeberg.org/tuxMode).
- **Coach reads streamed replies from local endpoints** (Android): a greeting from OmniRoute or a similar OpenAI-compatible proxy that streams its reply now shows in the coach instead of an error. Follow-up on Codeberg [#8](https://codeberg.org/fitguy/Chompass/issues/8) by [@darkxylese](https://codeberg.org/darkxylese).

## [3.21.0] - 2026-08-19

### Added

- **Local AI endpoints over plain HTTP** (Android): an Allow insecure HTTP switch in Settings → AI & Speech lets custom and Ollama endpoints use http:// URLs in release builds, for example on a home network. Off by default. Cloud providers use https. Follow-up on Codeberg [#8](https://codeberg.org/fitguy/Chompass/issues/8) by [@ARR8](https://codeberg.org/ARR8).
- **Ollama endpoints trust certificates you install** (Android): custom endpoints already did. Remote Ollama servers with your own CA now connect the same way.
- **Clearer local-endpoint errors** (Android): blocked plain HTTP and untrusted certificates now explain what to do (turn on Allow insecure HTTP, or install the CA on the phone) instead of showing a raw network error.
- **Polish and Turkish language packs** (Android + web): Chompass now speaks 18 languages. Polish and Turkish cover the full Android app, from onboarding through the diary, coach, widgets, and safety notices, plus the web app's core screens. Choose them in Settings → App & Display → Language.
- **Full Android translations** (Android): Russian, Ukrainian, Italian, Dutch, Brazilian Portuguese, Romanian, Azerbaijani, Hindi, Japanese, Korean, Simplified Chinese, and Arabic now cover the whole app, not just the main screens. French, Spanish, and German pick up the last missing strings.

### Changed

- **Log again shows recent and frequent foods** (Android + web): Add Food now has two scrollable rows under Log again, recent on top and frequent below. The extra hint under the heading is gone.
- **Add Food tiles, nutrition badges, and goal wheels** (Android + web): Add Food tiles share one height. The weight-chart legend is the shorter "Weigh-in". On Android, letter badges in the nutrition sheet sit on center, and goal wheels no longer repeat the nutrient name as a title.

## [3.20.0] - 2026-08-19

### Added

- **OLED appearance mode** (Android): a new OLED option in Settings → App & Display → Appearance turns the app and all four home-screen widgets true black, so OLED screens can switch pixels off. Text and accent colors stay the same as Dark mode. Choosing Light or Dark explicitly now also applies to the widgets, not just the app.
- **Per-app language selector** (Android): a Language row in Settings → App & Display switches the whole interface to any of the 16 supported languages, independent of the system language. The choice is saved and survives restarts; System follows the device language.
- **Wheel pickers for entering values** (Android): calories, macros, serving size, meal times, water, manual activity, AI settings, and photo notes now use scrollable wheel pickers instead of typed fields. Time wheels follow the 12 or 24 hour format of the app language.
- **Buy fitguy a yogurt** (Android + web): a Ko-fi donation link now appears in the app's About screen, the website footer and download page, the PWA About screen, and the README. The F-Droid listing's donation link points to Ko-fi instead of the repository. Closes Codeberg [#36](https://codeberg.org/fitguy/Chompass/issues/36) by [@tpapastylianou](https://codeberg.org/tpapastylianou).

## [3.19.0] - 2026-08-18

### Fixed

- **Numbers, dates and decimals now follow the app locale** (Android + web): diary entries, recipes, results, wheel pickers, birthday age and coach dialogs all use locale-aware formatting instead of US defaults. Medium dates are now locale-natural.
- **TalkBack reads week strip, onboarding pickers, swipe rows and the hero arc correctly** (Android): accessibility semantics added so screen readers announce these elements properly.
- **Empty macro cards render as bare tracks** (Android): the calorie ring no longer shows broken layout when a macro has no data.
- **Picker sheets use unified primary button styling** (Android): the iOS-style capsule button now appears consistently across picker dialogs.
- **Calorie accent color unified with the theme primary** (Android): the ring and accent elements now match the Material3 color scheme.
- **Wheel picker follows external selection, icons honor iconSize, chips have semantics** (Android): the wheel no longer fights programmatic selection, icons respect sizing, and chips are accessible.
- **Coach preview uses the production send button** (Android): visual consistency between preview and live coach.
- **Photo memory usage capped to the stored-image limit** (Android): in-memory decodes no longer exceed the on-disk cap, reducing OOM risk on large images.
- **Update Available row explains F-Droid delivery** (Android): the about screen now clarifies that updates come via F-Droid, not the Play Store.

## [3.18.0] - 2026-08-18

### Added

- **Macro goals rise with the active-burn target** (Android + web): on an active day the calorie ring can show a higher goal than the stored budget, and the protein, carbs and fat cards now scale up with it so they agree with the ring. Keto mode keeps the base split. Closes Codeberg [#38](https://codeberg.org/fitguy/Chompass/issues/38) by [@neshamon](https://codeberg.org/neshamon).

- **The on-device model joins the AI fallback options** (Android): when a provider call fails, the app can now use the on-device model as the fallback target. It appears in the fallback list under Settings → AI & Speech once a model is downloaded. Closes Codeberg [#37](https://codeberg.org/fitguy/Chompass/issues/37) by [@ARR8](https://codeberg.org/ARR8).

### Fixed

- **Typed entries no longer close by accident** (Android): a downward drag on the note sheet, or on an entry sheet while typing, no longer dismisses the sheet mid-entry. Dismissal stays on the handle, the scrim and the cancel button. Backing out of an Add food tool returns to the grid. Closes Codeberg [#30](https://codeberg.org/fitguy/Chompass/issues/30) by [@dpile103](https://codeberg.org/dpile103).

- **The onboarding pace line keeps its spacing** (Android): the estimated-days line on the goal-pace screen no longer runs the number into the word before it ("in30 Tagen" in German).

- **Duplicate weight rows no longer appear after WebDAV sync** (Android + web): rows with the same date and weight, written by the app or the web app, now merge into one row instead of piling up with every sync. Closes Codeberg [#39](https://codeberg.org/fitguy/Chompass/issues/39) by [@tuxMode](https://codeberg.org/tuxMode).

- **The last sync time shows in your local time zone** (Android): the sync screen used to show the raw UTC timestamp. It now shows the local time. Closes Codeberg [#40](https://codeberg.org/fitguy/Chompass/issues/40) by [@tuxMode](https://codeberg.org/tuxMode).

- **Edit Food Entry shows no AI controls when AI is off** (Android): with AI features turned off, the edit sheet now only shows a plain note field and a Save button. The note on a logged entry stays editable, and no AI call can be started from anywhere in the app.

## [3.17.2] - 2026-08-17

### Fixed

- **WebDAV sync and sync-file import no longer drop food photos and emoji** (Android + web): after a successful sync or import, food photos were replaced by the default picture and emoji were lost. Photos are still kept out of the backup file on purpose, but they now stay in place locally, and emoji are part of the backup again. Fixes Codeberg [#34](https://codeberg.org/fitguy/Chompass/issues/34) by [@tuxMode](https://codeberg.org/tuxMode).

## [3.17.1] - 2026-08-17

### Fixed

- **Settings values line up on the right again** (Android): values and their arrows sit at the right edge of each row again. Long labels still wrap instead of stacking letter by letter.

## [3.17.0] - 2026-08-17

### Added

- **Turn off all AI features** (Android + web): a new switch under Settings → AI &amp; Speech (Android) and AI &amp; Speech (web) turns off everything that sends data to an AI provider: the coach, photo/text/voice food logging, "What if?" and AI goal suggestions. The app keeps working without AI: barcode scanning, food search, manual entry, saved meals, water, sync and Health Connect all stay on, and goal calculations fall back to the built-in formulas. Part 2 of Codeberg [#20](https://codeberg.org/fitguy/Chompass/issues/20) by [@HattDroid](https://codeberg.org/HattDroid).

- **The app is now fully translated into Spanish and French** (Android): the whole Spanish and French packs are complete, from onboarding and settings to analysis and AI error messages, in one consistent voice: informal Spanish, formal French.

### Fixed

- **Long settings labels no longer break apart** (Android): a settings row with a long label and a long value, for example the food log sort order in German, used to squeeze the label until every letter sat on its own line. Labels now wrap naturally and values end with an ellipsis.

- **The result sheet's side-by-side actions fit** (Android): when both the tip and the add-photo action are shown with long labels, the second button no longer collapses letter by letter; both truncate cleanly.

- **"Add next ingredient" is translated** (Android): the add-to-meal action on the result sheet now shows in Arabic, Azerbaijani, Hindi, Italian, Japanese, Korean, Dutch, Brazilian Portuguese, Romanian, Russian, Ukrainian and Chinese instead of English.

- **The photo entry sheet no longer shakes when swiping** (Android): the sheet that shows a photo before analysis stays steady while scrolling and with the keyboard open.

- **A photo with a barcode no longer fails when AI cannot run** (Android): when food analysis is unavailable, the app now shows the product from the barcode or QR code in the photo instead of an error. The product data was already being read for the AI; it now doubles as the fallback.

- **Log Weight and Log Body Fat popups scroll when full** (Android): the Advanced date and time section and the Save button stay reachable on small screens and at large font sizes. Closes Codeberg [#29](https://codeberg.org/fitguy/Chompass/issues/29) by [@tuxMode](https://codeberg.org/tuxMode).

- **Adding a search result no longer fails on some products** (Android): some products found in the food search could not be added because their code does not pass the standard check digit, even though Open Food Facts lists them. They now add normally. Follow-up to Codeberg [#26](https://codeberg.org/fitguy/Chompass/issues/26) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **Barcode scanning prefers the retail barcode on mixed labels** (Android + PWA): when a label carries both a barcode and a QR or Data Matrix code, the scan now uses the barcode, which is the code the food database lists. Follow-up to Codeberg [#24](https://codeberg.org/fitguy/Chompass/issues/24) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **The serving unit on barcode and AI entries is translated** (Android + PWA): products added from a barcode or food analysis used to show the unit "serving" in English even in other languages. It now shows in the app language.

- **App-generated messages are translated** (Android): the adaptive-goals update message, the goal update message, and the chart loading label now show in the app language instead of English.

## [3.16.1] - 2026-08-16

### Fixed

- **German and Russian labels fit at large font sizes** (Android): compact labels in German are shortened (for example "Mittag" instead of "Mittagessen"), Russian macro status lines use the shorter suffix form, and the macro card's status line shrinks to fit long values. Chips, tabs, buttons, meal slots, and bottom-nav labels no longer truncate or overflow.

## [3.16.0] - 2026-08-16

### Added

- **Reminder notifications open the right tab** (Android): tapping a weight or body-fat reminder now lands on the Progress tab instead of the main page; other reminders still open the main page. Closes Codeberg [#27](https://codeberg.org/fitguy/Chompass/issues/27) by [@DontBlameMe](https://codeberg.org/DontBlameMe).

- **Hide the coach tab** (Android): a new switch under Settings → AI &amp; Speech removes the coach tab from the bottom bar. The coach feature itself stays enabled; a full AI-off switch is planned. Part 1 of Codeberg [#20](https://codeberg.org/fitguy/Chompass/issues/20) by [@HattDroid](https://codeberg.org/HattDroid).

- **The app is now fully translated into German** (Android): the whole German pack is complete, from onboarding and settings to analysis and AI error messages, in one consistent informal voice. Community full-pack translation contributed by [@1260er](https://codeberg.org/1260er).

### Fixed

- **Food analysis no longer gets stuck on "Analyzing..."** (Android): food photos and notes now stop with a clear message when the AI provider stalls instead of finishing, and a result that arrived but never closed is kept instead of being left waiting forever. Closes Codeberg [#25](https://codeberg.org/fitguy/Chompass/issues/25).

- **The window no longer fights the light theme choice** (Android): the window behind the app (splash aside) used to follow the system dark setting even when you picked Light in the app. It now stays neutral and lets the app's own setting decide the look, so toggling dark on the phone can't leave a dark frame around the light app. Follow-up to Codeberg [#28](https://codeberg.org/fitguy/Chompass/issues/28) by [@DontBlameMe](https://codeberg.org/DontBlameMe).

- **Searching for food no longer closes the app while you type** (Android): a food search that is replaced by a new one now stops cleanly instead of piling up background requests, and offline food-database lookups no longer run at the same time, so the search sheet stays stable. Follow-up to Codeberg [#26](https://codeberg.org/fitguy/Chompass/issues/26) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **Barcode scanning keeps trying until it reads the code** (Android + PWA): a half-read or unreadable frame no longer stops the scan with an error; the camera keeps scanning until the full code is read, so products scan more reliably. Follow-up to Codeberg [#24](https://codeberg.org/fitguy/Chompass/issues/24) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **Turning off the "Ask for a Photo Note" setting no longer asks before analyzing** (Android): with the setting off, analyzing a food photo with no note runs straight through instead of asking "continue without a note?" every time. Reported by [@1260er](https://codeberg.org/1260er).

- **Searching for food no longer closes the app on incomplete products** (Android): a search hit missing one of the three macros (some Open Food Facts products only list some) used to crash the results list while it drew, closing the app to the home screen with no message. It now shows a dash for the missing value instead. Follow-up to Codeberg [#26](https://codeberg.org/fitguy/Chompass/issues/26) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **The calorie ring's base marker stays visible** (Android): with Add Active on, the tick where your sedentary budget ends and the activity-earned zone begins no longer disappears once you eat past the base budget. The boundary now draws on top of the eaten fill.

- **Release builds ignore debug-only test commands** (Android): the extras that seed sample data, reset onboarding, or restore a test snapshot now only work in debug builds. On release builds, any app could previously fire them and overwrite your diary with sample data.

- **Malformed links and oversized images no longer crash the app** (Android): a `chompass://` link with an unknown destination is ignored instead of crashing, and sharing a very large image skips it instead of running out of memory.

- **AI results are checked before they are saved** (Android): food values from AI that are missing, negative, or absurd are clamped or dropped instead of landing in your diary as-is.

## [3.15.0] - 2026-08-15

### Added

- **Barcode scanning reads QR and Data Matrix codes** (Android + PWA): the square matrix codes printed on many packages now scan like a barcode, and products found in the Open Food Facts database log the same way. Codes that only carry an internal number are ignored. Follow-up to Codeberg [#24](https://codeberg.org/fitguy/Chompass/issues/24) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **Onboarding explains what goes to your AI provider** (Android + PWA): during setup and under Settings → AI & Speech, the app now spells out which data leaves the device for each provider: food photos and meal notes for food analysis, "What if?" impact with today's diary totals, coach chat with your profile and recent logs, and your profile when AI estimates goals. Only the on-device Gemma 4 models keep everything on your phone; Ollama runs on your own computer. The web app always uses a cloud provider and says so in its onboarding. The Privacy Policy gains a data-sharing table.

### Fixed

- **Barcode scan now says why it failed** (Android): scanning a product that is not in the Open Food Facts database now shows a clear "product not found" message instead of "something went wrong", and temporary Open Food Facts hiccups are retried automatically before giving up. Closes Codeberg [#24](https://codeberg.org/fitguy/Chompass/issues/24) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **Fixing a food's weight no longer changes its nutrition** (Android): for foods that came from other apps (diary import) and have no recorded serving, correcting the weight in the edit screen used to rescale the macros, which were already correct. The weight can now be corrected freely, and only counts as a serving once you set it yourself. Follow-up to Codeberg [#10](https://codeberg.org/fitguy/Chompass/issues/10) by [@felixbrucker](https://codeberg.org/felixbrucker).

- **WebDAV sync no longer crashes on some Huawei phones** (Android): on older Huawei EMUI builds based on Android 10, saving your diary to a WebDAV server stopped with an error and the sync never completed. Closes Codeberg [#23](https://codeberg.org/fitguy/Chompass/issues/23).

- **Plainer English wording** (Android + PWA): dialogs and settings copy reworded for clarity. Other languages are unaffected.

## [3.14.0] - 2026-08-15

### Added

- **Home ring spans your whole expected day** (Android): with _Add Active_ on, the calorie ring now runs from zero to your projected daily burn, sedentary goal plus your usual active burn, instead of starting at the base goal in the morning. The goal line reads against that expected total, and the caption shows how much of your usual active burn you have covered so far, turning a different color once you burn more than usual. The calorie widget shows the same expected goal and remaining.

- **Reasoning effort for OpenRouter models** (Android + PWA): a new _Reasoning effort_ option under Settings → AI & Speech controls the thinking budget of reasoning-capable models. Auto keeps the app default; Low to High trade speed and token cost for accuracy on hard photos or logs. Closes upstream [#194](https://github.com/aopv/fud-ai/issues/194).

- **A separate model for photos** (Android + PWA): _Vision model_ under Settings → AI & Speech lets photos use a different model than text, per provider. Leave it on _same as Model_ for today's behavior, or set a vision-capable model when your main model is text-only. Closes upstream [#195](https://github.com/aopv/fud-ai/issues/195).

- **Fixed launcher icon option** (Android): a new switch in Settings, next to Theme Color, keeps the launcher icon teal and stops it from following the theme color or wallpaper. Useful on launchers that briefly hide or close the app when the icon changes.

### Fixed

- **Morning budget no longer includes a guessed active burn** (Android): with _Add Active_ on, the home ring and widget now use the active calories actually recorded so far, zero until your first workout or sync of the day, instead of substituting a whole-day estimate that inflated the budget and then dropped when the first measurement landed. The estimate still applies when no activity source is connected at all.

- **Active calories match the day you're viewing** (Android): with Health Connect connected and _Add Active_ on, the home ring's active burn and budget no longer show a previous day's value after switching days or reopening the app. Closes Codeberg [#22](https://codeberg.org/fitguy/Chompass/issues/22) by [@HattDroid](https://codeberg.org/HattDroid).

- **Changing the theme no longer closes the app on some devices** (Android): on some Xiaomi and Samsung launchers, switching dark or light mode or the theme color could drop you back to the home screen when the launcher icon color changed. The icon now updates only while the app is in the background, and a light wallpaper no longer turns the launcher icon gray. Closes Codeberg [#13](https://codeberg.org/fitguy/Chompass/issues/13) by [@armishinwn](https://codeberg.org/armishinwn) and [#21](https://codeberg.org/fitguy/Chompass/issues/21) by [@HattDroid](https://codeberg.org/HattDroid).

## [3.13.0] - 2026-08-14

### Added

- **New default AI model**: photo and text food analysis now uses Gemini 3.7 Flash by default, with better accuracy for the same free-tier cost. Your saved model choice is untouched, and the free fallback stays the high-quota Flash-Lite model.
- **AI model availability hints**: the model picker now flags paid-only models (Pro models need billing on your AI Studio project) and notes when free-tier availability varies by account and region. The same note appears during onboarding.
- **Clearer AI error messages**: when a provider can't find the model you picked, the app now explains that it may be paid-only, region-restricted, or a wrong endpoint, and points to the fix, instead of showing raw provider text. The rate-limit message now points free-tier users at the Flash-Lite model.

- **Custom serving sizes for any food** (Android): tap the pencil next to the serving unit in any food review or edit flow to rename it and set its weight (a 120 g pizza slice can become "big slice" at 180 g). Works from plain grams too: a dish without a suggested unit (a homemade curry, a stew) can get a named serving like "bowl" at 300 g, and the serving survives later name edits. The entry remembers the custom serving, and quantity changes scale from it like before. Available in manual entry, AI photo/text results, saved entries, and ingredient rows.
- **More nutrients in manual entry** (Android): the manual food dialog now records the optional nutrients, not just fiber. Tap _More Nutrition_ to expand the full list (sugars, fat types, cholesterol, sodium, potassium, vitamins, minerals, omega-3) and fill in the values you know; they land on the entry like any other logged nutrient.

### Fixed

- **Open food-entry dialogs survive rotation** (Android): rotating the phone no longer closes the in-progress text, voice, camera, or manual entry flow and discards what you typed. Captured photos and the photo review sheet already survived; now the open-sheet state and typed drafts do too.
- **Manual entry dialog scrolls when full** (Android): with _More Nutrition_ expanded, the dialog content scrolls within the screen, so Save stays reachable on small screens and at large font sizes.

## [3.12.0] - 2026-08-13

### Added

- **Weather input for the dynamic water goal** (Android): the expected-high temperature behind the +4 %/°C factor can come from two sources: the manual °C wheel (default, unchanged) or Open-Meteo, which finds today's forecast high for a searched city. No account, no key, no location permission; attribution is shown in Settings. When no fresh forecast exists, the manual value is the fallback, so the goal, reminders, and widgets keep working.
- **Body-measurement trend plots** (Android): the Progress tab can now chart how each body measurement changes over time, with one card per site: current value, net change over the selected range, and a trend line. Off by default: enable sites in _Settings → App & Display → Customize progress_, which also hosts the Progress default range. Data comes from Personal Info → Body measurements. Plots follow the 1W to All range chips and the cm/in unit setting. Closes Codeberg [#18](https://codeberg.org/fitguy/Chompass/issues/18) by [@dorian-grosch](https://codeberg.org/dorian-grosch).

### Fixed

- **"What if?" popup scrolls when the suggestion is long** (Android): the dialog now scrolls within a fixed height, so long AI suggestions stay readable on small screens and at large font sizes. Closes Codeberg [#17](https://codeberg.org/fitguy/Chompass/issues/17) by [@dorian-grosch](https://codeberg.org/dorian-grosch).

## [3.11.0] - 2026-08-13

### Added

- **Manual entry with serving quantity** (Android): the manual food dialog now has a _Serving_ card with quantity and unit, and the unit is suggested from the food name (pizza suggests slice, bread suggests slice, coffee suggests ml, the same heuristics the AI paths use). The serving is saved on the entry, so the edit sheet reopens with the right quantity, and later quantity changes scale from what you logged. Macros stay exactly what you typed. Untouched entries keep the old shape.
- **Copy and paste diary entries** (Android): long-press one or more food rows to enter selection mode, tap Copy, then tap the Paste chip to add the entries to any day you view. Pasted entries land as new rows in the current meal slot, batched into one write with Health Connect mirroring in the background, same as Copy from Day. The clipboard stays in memory until replaced or dismissed, and you can paste as often as you like. The chip shows a brief _Pasting…_ state while the write runs.
- **Copy from Day lets you pick the destination day** (Android): the sheet now shows a _Copy To_ row next to _Copy From_, so you can choose where the entries land without leaving the sheet (it still defaults to the day you're viewing). Handy for filling an old day with today's foods, or fixing a misfiled entry.

### Fixed

- **Logging no longer freezes after a quick save** (Android): a stale state could block every log, paste, and edit until the app restarted. All state writes are now atomic, so the race is gone.
- **Relog keeps the food photo** (Android): "Log again" (hub chips, Saved Meals, Copy from Day) now carries the entry's custom image over. The JPEG is copied to the new entry's own file on save, so both rows stay independent, and re-picking or deleting a photo on one entry leaves the other untouched. Closes Codeberg [#12](https://codeberg.org/fitguy/Chompass/issues/12) by [@armishinwn](https://codeberg.org/armishinwn).
- **Weekday initials follow the app language** (Android): the week strip's single-letter day labels come from the locale's narrow weekday names (Spanish: L M X J V S D) instead of hardcoded English M T W T F S S. Closes Codeberg [#15](https://codeberg.org/fitguy/Chompass/issues/15) by [@armishinwn](https://codeberg.org/armishinwn).
- **Widgets roll over to today at midnight** (Android): a background daily alarm just after midnight rewrites the widget snapshot, so a widget left on the home screen no longer shows yesterday's totals until the app happens to refresh it. Closes Codeberg [#16](https://codeberg.org/fitguy/Chompass/issues/16) by [@1260er](https://codeberg.org/1260er).
- **Analyze-food sheet** (Android): no more shaking at the scroll bottom. The same fix that cured the edit-food sheet now applies here. Closes Codeberg [#14](https://codeberg.org/fitguy/Chompass/issues/14) by [@armishinwn](https://codeberg.org/armishinwn).
- **Logging after a restart lands on the day you were viewing** (Android): if the app is killed while the food-analysis, photo, or note sheet is open, the restored sheet now remembers the diary day it was opened for, so an entry meant for yesterday no longer lands on today's log. Closes Codeberg [#16](https://codeberg.org/fitguy/Chompass/issues/16) by [@1260er](https://codeberg.org/1260er).
- **Saved Meals search covers your full history** (Android): searching now also matches foods older than the 30/90-day Recents and Frequent windows, so an old meal is findable again. Re-logging it keeps the original name, so it merges into the same food instead of becoming a "Name (2)".

## [3.10.0] - 2026-08-12

### Added

- **Arithmetic quantity entry** (Android + PWA): serving-quantity fields accept small math: `50×2`, `200−30`, `100÷4` resolve as absolute expressions (`× ÷` bind tighter than `+ −`), while `+20`/`-10` stay relative edits on the current amount. The serving card gains a `+ − × ÷` calculator row with a live `= result` preview; expressions commit to their resolved number on blur/unit change/save (Android collapses deltas immediately, as before). Locale-aware: comma decimals and whitespace parse in both implementations. Closes upstream [#171](https://github.com/aopv/fud-ai/issues/171).
- **Custom optional-nutrient goals clamp + vitamin D hint** (Android + PWA): free-form goal values are capped per nutrient (sanity guard; the wheel stays the quick pick), and vitamin D shows a live `mcg ≈ IU` conversion (1 mcg = 40 IU) while entering a custom value, so a 250 mcg / 10,000 IU goal is legible. Closes upstream [#173](https://github.com/aopv/fud-ai/issues/173).
- **Water log syncs to Health Connect** (Android): every logged drink is written out as a Health Connect `HydrationRecord` (tagged with the entry's UUID) when water tracking is enabled and the write permission is granted; deleting an entry deletes its record, and reconnecting backfills the whole log. After a reinstall or a new phone, the records Chompass itself wrote are read back (730-day window) and rebuilt into the local water log, recovering the original UUIDs so future deletes still match. The Progress wellness card keeps reading all hydration Health Connect holds: your own records included. Closes Codeberg [#9](https://codeberg.org/fitguy/Chompass/issues/9).
- **Water reminders say how much to drink** (Android): the reminder planner now computes the next-drink amount (_remaining goal ÷ cup size ÷ remaining window_) and the notification tells you: "Drink 300 ml · next in ~90 min". The Home water ring and the water widget show the next planned drink ("Next 18:20 · 300 ml"), and the reminder interval preview in Settings shows the per-cup quantity ("≈ every 90 min · 5 cups · 300 ml each"). The quantity rule is documented in the water register ([`CALCULATION_METHODS.md`](CALCULATION_METHODS.md)).
- **Ukrainian (uk) locale** (Android + PWA): complete 347-key catalog: Chompass's **16th language** (Android `values-uk` + PWA `uk.js`, both sides of the shared locale contract).

### Changed

- **Settings reorganized into per-domain screens** (Android): new **Food & Entry**, **Water**, **Notifications** and **Sync** sub-screens; App & Display shrinks from up to 24 inline rows to 7 static ones that deep-link to the domains; AI & Speech keeps provider wiring only. Settings become a **connected graph**: read-only cross-link rows navigate between related screens (Goals ↔ Water, Water ↔ Notifications, AI → Food & Entry, Data → Sync) with a `from` nav argument so the back label retraces the path; dependencies are shown disabled with a link instead of hidden (the water-reminder toggle stays visible). A new **Suggestions** card on the hub shows up to 3 dismissible nudges (water tracking, reminders, Adaptive Goals, Health Connect, notifications, WebDAV backup) gated by install age: rows only navigate, nothing is auto-enabled. Consistency pass: _Auto_ chip replaces the lock glyph, shared footnote and related-links composables, danger-zone separation for Clear Food Log / Delete All Data. **No behavior, storage, or formula changes to existing settings keys.** Plan and execution log: [`archive/SETTINGS_OVERHAUL_PLAN.md`](archive/SETTINGS_OVERHAUL_PLAN.md).
- **Localization hygiene** (Android + PWA): 1,551 verbatim English copies removed from the 15 locale packs (Russian copies translated, neutral formats and brands dropped: the Android string check now fails on phrase-level EN-identical values); hardcoded UI text moved to `strings.xml` (native speech errors, camera flash labels, WebDAV/sync messages, on-device download failure, AI provider errors); PWA catalogs gained 63 keys and the i18n test now asserts no EN copies. The onboarding tagline was rewritten to plain language ("Track meals, stay balanced") and re-translated.

### Fixed

- **Fallback AI provider keeps its own base URL and API key** (Android): main and fallback slots no longer share one stored URL/key per provider: a fallback that reuses the primary provider (e.g. a second OpenAI-compatible endpoint with a different model) keeps its own endpoint and key instead of silently inheriting the primary's after restart. Fallback-slot values live under separate keys (`customBaseURL_fallback_*`, `apikey_fallback_*`); existing primary values are untouched. Users with a same-provider main+fallback should re-enter the fallback URL/key once.

## [3.9.0] - 2026-08-11

### Added

- **Dynamic water goal + adaptive reminders** (Android, **Beta**, opt-in, default off): the daily water goal adapts to body weight (35 ml/kg), the expected high temperature (manual entry, no location permission), profile activity level, and optionally subtracts water from food (coarse 60 % of diary grams, capped 1 L). The water reminder becomes a **drinking window + cup size plan** (defaults 08:00–21:00, 300 ml): reminders fire at an interval of _remaining goal ÷ cup ÷ remaining window_ (e.g. 2,500 ml ÷ 300 ml over 13 h → about every 90 min), **recalculated after every entry** so logging a glass immediately re-paces the next reminder; goal reached or past the window end silences the chain until the next morning. Home water ring shows the computed goal with a tappable _auto_ badge (jumps to Settings); the widget goal follows the calculator. Shipped with a **medical disclaimer** (estimate, not advice; consult a doctor if you have a health condition, and always drink enough even when the app does not remind you) in Settings next to the feature, in the Safety &amp; Medical notices, and in the onboarding safety card. Docs: WATER-DYN-A/B/C in [`CALCULATION_METHODS.md`](CALCULATION_METHODS.md) (science-backed audit trail: EFSA 2010 / IOM 2004 AIs, ACSM 2007 exercise sweat rates, 19–30 % food-moisture share). Closes Codeberg [#3](https://codeberg.org/fitguy/Chompass/issues/3) by [@1260er](https://codeberg.org/1260er).
- **Pick the emoji or photo shown for a food entry** (Android): tap the hero icon in the edit-food sheet to open a picker: 44 food emojis in a grid, a _Set photo_ action (system photo picker), and _Remove photo_; photos are stored under the entry's own filename so re-picking overwrites in place without orphans. Closes Codeberg [#5](https://codeberg.org/fitguy/Chompass/issues/5) by [@armishinwn](https://codeberg.org/armishinwn).
- **Custom AI endpoints trust phone-installed CA certificates** (Android): self-hosted OpenAI-compatible servers are reachable again in release builds: cleartext LAN (`Cleartext is not allowed`) and self-signed HTTPS with the root CA installed on the phone (`Trust anchor for certification path not found`) both work. Cloud providers, OLLAMA loopback, WebDAV and STT keep the platform default, so a user-installed CA can never intercept cloud AI traffic. Closes Codeberg [#8](https://codeberg.org/fitguy/Chompass/issues/8) by [@darkxylese](https://codeberg.org/darkxylese).
- **Auto-capitalized AI food names** (Android): AI-generated ingredient and meal names are now title-cased ("grilled chicken breast with rice" → _Grilled Chicken Breast with Rice_, "hähnchen mit reis" → _Hähnchen mit Reis_) so they look consistent with manually entered foods; connector words (with/and/mit…) stay lowercase, and acronyms, brands and numbers are untouched. Closes Codeberg [#7](https://codeberg.org/fitguy/Chompass/issues/7) by [@Professional-Human](https://codeberg.org/Professional-Human).

### Changed

- **Cheaper AI coaching** (Android): the coach system prompt now uses Anthropic prompt caching: the byte-stable prefix (persona, tool guidance, profile, formulas) carries `cache_control: ephemeral`, while only the per-day tail (date, forecast, entry counts) re-sends, cutting BYOK token spend on every coach turn. Closes Codeberg [#1](https://codeberg.org/fitguy/Chompass/issues/1) by [@ILoveCats17](https://codeberg.org/ILoveCats17).
- **Resilient Open Food Facts search** (Android): transient backend failures (503 / non-JSON / network) retry per candidate with backoff, and failures no longer end the search: the query walks a candidate chain (full → without the separately-picked brand → drop the brand-ish first token → drop the last token), so "Aldi Laugen" still surfaces Laugen products when the AND query misses or hiccups; one empty-but-valid response is retried once before shortening (OFF intermittently answers empty then hit). Search cards show the plain product name with the brand as a separate field, no more doubled brand ("Aldi Aldi …"). Closes Codeberg [#4](https://codeberg.org/fitguy/Chompass/issues/4) by [@vincentmathis](https://codeberg.org/vincentmathis).

### Fixed

- **Stored food photos keep their orientation** (Android): EXIF rotation is baked into the stored JPEG, so camera/gallery photos no longer appear sideways.
- **Edit-food sheet** (Android): no more shaking or frozen list: the overscroll no-op now forwards scroll deltas like foundation's own, and the sheet zeroes the content-window insets, so drags scroll the content instead of bouncing the sheet. Closes Codeberg [#6](https://codeberg.org/fitguy/Chompass/issues/6) by [@armishinwn](https://codeberg.org/armishinwn).
- **Water quick-log presets sheet** (Android): up to 5 wheel pickers no longer push Save off-screen on small screens or at large font scale: wheels scroll within the remaining height, and add/remove + Save stay pinned. Closes Codeberg [#2](https://codeberg.org/fitguy/Chompass/issues/2) by [@1260er](https://codeberg.org/1260er).
- **Search food sheet** (Android): no more "The coroutine scope left the composition" error when deleting typed text mid-search: cancelled in-flight searches no longer write results or errors, clearing the field invalidates any pending search, and a failing source (e.g. one offline DB) can no longer hide the other sources' hits.

## [3.8.0] - 2026-08-07

### Added

- **Calorie hero upgrades** (Android): the Home ring now shows an **activity-earned tail** and an **active-burn arc** with ramp progress toward a typical day's burn, and a new info button opens a **calorie budget explanation dialog** that shows how today's budget is composed (also reachable from the diary gauge).
- **Live demo hero: mock scanning viewfinders** (web): the barcode beat now plays a drawn EAN-style code under a sweeping laser line in the real viewfinder before the Open Food Facts product card lands, and a new **plate-scan beat** frames a drawn salmon-and-rice plate, captures it, and streams the scripted analysis (macros fill in live, review-first, ring rise). Both feeds are pure CSS/SVG inside the demo shell, no camera and no video file, and they pause with the hero and freeze under reduced motion.
- **Website live hero demo upgrades**: wide screens get a **split stage** (the app on the left (phone-proportioned 620×1330 canvas, bigger than before), a live per-scene description panel on the right; the canvas is no longer an 826px-wide stretched layout, so the app looks like a real phone screen. The full-phone frame now appears **once per page load** (intro) instead of every loop, the home route renders immediately and seeds the demo database in the background so the stage fades in on a painted app screen (no blank first paint), and the AI-analysis beat **quick-cuts** to the analysis overlay (short camera duration instead of panning across the dark full-screen overlay) and then crops the final-size partial card, eliminating the dark "blank screens" during streaming. Scenes whose targets appear late are re-resolved by the camera (sheets no longer flash into an unreadable frame), tall review sheets are framed top-first, and the Progress beat is now a **warp-speed weight sequence**: close-up on noisy daily weigh-ins that rapidly expands 1M → 3M → 6M → 1Y → All across 2 years of history, ending on the current/goal/net stats and the weight-forecast card. The PWA source is now a **Hugo static mount** so the dev server never serves a stale `public/app/`, and opening the built page from `file://` shows a "needs a web server" hint instead of blocked-resource security errors.
- **Enter custom value** for every wheel-picked goal (calories, macros, keto net carbs, optional nutrients): type any non-negative number instead of scrolling the preset range: e.g. a 10,000 IU (250 mcg) vitamin D goal (Android).
- Serving-quantity fields accept **relative edits**: `+20` adds 20 to the current amount, `-10` subtracts (results at or below zero are ignored), in any unit: grams, slice, cup (Android).
- Add Food **Search food** sheet (Android): type to search **Open Food Facts** (live), **USDA FoodData Central** (offline), and the **Swiss Food Composition Database** (offline, en/de/fr/it names) with per-source chips and a provenance badge on every hit. Picking a hit prefills the review sheet with full micronutrients and the source stamped on the diary entry (`search` source; `grounding.sourceKind` = `usda` / `openFoodFacts` / `swiss`).
- Offline food databases now ship in all Android builds (~5.3 MB): the USDA Foundation+FNDDS SQLite (was debug-only) and a new Swiss SQLite built from the federal naehrwertdaten.ch CSVs (`scripts/build_swiss_food_index.py`). Grounded entry stays disabled.

- **Now on F-Droid:** `app.chompass` listing is live: install and auto-update through the F-Droid client ([f-droid.org/packages/app.chompass](https://f-droid.org/packages/app.chompass/)). Website and README download options updated (F-Droid first).

### Changed

- **Faster food entry** (Android): the review sheet dismisses right after the local commit: the diary row and cleared pending draft commit in one DataStore edit and the Health Connect mirror runs in the background; progressive-meal **Log meal**, **Copy From Day**, and recipe logging batch into a single DataStore edit instead of one full-file write per row. Hub recents/frequents read the diary snapshot once, aggregate off the main thread, prefetch on the Add Food tap, and cache per day.

### Fixed

- **ADD_ACTIVE gauge base** (Android): with **Energy Burn Goals** on, the sedentary base split and fallback now use the measured Health Connect active average instead of the PAL estimate (`tdee − bmr`), so the Home ring and widget budget converge to the stored goal on a typical day instead of a deflated value (e.g. 1448 instead of ~1903).

## [3.7.0] - 2026-08-03

### Added

- Photo accuracy tip card on early photo analyses, with dismissible guidance (Android).
- Settings toggle **Ask for a photo note**: highlight the note before Analyze; after repeated empty skips, offer to stop asking (Android).
- Dedicated onboarding **Before you start** disclaimers step (Android).
- PWA progressive meal draft and manual active burn logging (parity with Android).

### Changed

- Photo entry uses a lightweight pre-Analyze staging sheet (note, optional label/extra photos), then morphs into the Log sheet with a ready-gate; mid-flight tip or add-photo can re-analyze (Android).
- Confirm before analyzing with an empty note or fewer than two photos (Android).
- Onboarding AI setup: recommend Google AI Studio; skip AI with confirmation (Android + PWA).
- Background Health Connect sync is feature-gated (`READ_HEALTH_DATA_IN_BACKGROUND`) and requests that permission when enabled; history read is requested on connect when the module supports it (Android).
- Native speech recognition resolves usable `RecognitionService` packages more reliably (including third-party engines) and surfaces a clear error when none is available in the profile (Android).
- README / PRIVACY / F-Droid notes: APK vs framework HC, no sandboxed-Play requirement, file import fallback on de-Googled ROMs.

### Fixed

- Meal-header summaries on Home now show real combined fiber (Fi) and sugar (S) values when those chips are enabled, instead of 0 (Android + PWA).
- Health Connect availability copy no longer tells Android 14+ users to install the Play Store HC APK; status-aware messages cover update-required vs unavailable, with Open Health Connect / Play Store actions where appropriate (Android).

## [3.6.2] - 2026-08-01

### Fixed

- In-app Photo → Gallery uses an Activity-registered Photo Picker and app-scoped `FoodPhotoSession`, so picks open the multi-photo review sheet instead of dropping to Home (Android). Gallery no longer writes the share-image inbox.
- Notification taps target the enabled launcher icon alias (same as share/shortcuts), avoiding a second `MainActivity` that can steal entry results (Android).

## [3.6.1] - 2026-08-01

### Changed

- Add Food “Log again” chips prefer foods that match the current meal slot, then soft-boost favorites within that meal (Android + PWA).
- Ingredient-row macros use themed kcal/P/C/F colors; AI progressive analysis shows clearer nutrition rows (Android).
- Refreshed launcher and branding icons (new mark across densities; website logo and OG image).

### Fixed

- Gallery food-photo pick opens the multi-photo review sheet again instead of silently returning to Home (Android).
- Launcher Camera / Voice / Barcode shortcuts target the enabled launcher icon alias (same as share), so image capture and gallery pick no longer die on the Home screen after selecting a photo (Android).
- Launcher Voice (and Barcode) shortcuts keep their destination in the sticky inbox until the sheet dismisses, and System theme no longer remounts the whole UI on every resume: so Voice opens instead of dropping to Home (Android).

## [3.6.0] - 2026-08-01

### Added

- Protein goal modes: grams/day, g/kg body weight, or g/kg lean mass (Android Settings + PWA); rate modes update daily grams when weight or body fat changes.
- Manual active burn log from Add Food (Android): name + kcal merges into today’s ADD_ACTIVE budget (with Health Connect or activity-level estimate).
- Add Food “Log again” chips prefer favorites, then recents, then frequent (Android + PWA), with empty-state guidance.
- Progress chart default range setting, with last-viewed range remembered (Android + PWA).
- Display-only 7-day moving-average weight trend on Progress charts (Android + PWA); not used by Adaptive Goals.

### Changed

- Food review sheets put name, serving, macros, and meal first; portion check, ingredients, micros, and What-if sit below (Android + PWA).
- Clearer ADD_ACTIVE calorie-mode copy on Home and Home Display settings; waiting hint when burn is still zero.
- Share or pick up to 10 food photos into the multi-photo review sheet (Android; was capped at 2 for share-ins).
- PWA desktop home hero (≥900px): week-strip day arrows and horizontal calorie/macro bars; mobile keeps the semicircle gauge and vertical tubes.

### Fixed

- Sharing images into Chompass while launched from a launcher shortcut no longer drops the inbox when Home is stopped (Android).
- Gallery multi-photo import survives activity recreation more reliably (Android).

## [3.5.1] - 2026-08-01

### Added

- Health and accuracy disclaimers on onboarding plan-ready (Android + PWA): not medical advice; photo estimates and vague portion labels are often wrong; AI/LLM output is estimates only.
- Accuracy note under Android Settings → Safety & Medical.

### Changed

- PWA onboarding is fully localized across the shared 15-locale set (steps, choices, AI setup, plan-ready), not only welcome/CTA buttons.

## [3.5.0] - 2026-07-31

### Added

- Opt-in WebDAV **Sync on open** (Android + PWA): once per local day when the app is opened; off by default. Manual Sync now unchanged.
- Android launcher long-press shortcuts for Camera, Voice, and Barcode food logging.
- Meal constituents + g/unit (#154): composite AI meals can return editable `constituents[]` with per-row serving units; bounded client reconcile keeps row totals aligned with the meal. Diary **1.2**, sync **1.1**, and meal-share **v2** round-trip serving units and constituents (older versions still import).
- Settings toggle **Meal ingredient breakdown** (Android + PWA): opt out of AI `constituents[]`. Always off for on-device Gemma; on-device also skips the extra AI serving-unit call and uses heuristics instead.

### Changed

- Food review sheets (Android + PWA) show grouped ingredient rows: scale, edit, add, or remove constituents; meal macros follow the rows.
- Adaptive launcher icons (API 26+) with themed backgrounds.

### Fixed

- Clearer error when Gemini rejects the request because the network location is unsupported (VPN / region guidance).

## [3.4.0] - 2026-07-31

### Added

- Streaming AI food analysis: calories and macros fill in as the provider responds (Android and PWA when SSE is available).
- Ask AI to correct on a logged entry: quick chips, note, before/after field diff, then Save (Android and PWA).
- Quick context chips on photo review (No oil, Extra cheese, Large portion, Grilled).
- Shared 15-locale UI contract: PWA Language setting with core-surface catalogs; Android locale-aware date/number formatting.

### Changed

- Modal bottom sheets stay open while a busy operation is in progress (no accidental drag-dismiss).
- Photo context and edit-entry copy clarified (“Tell AI what this is”, “Ask AI to correct”).

## [3.3.3] - 2026-07-31

### Fixed

- WebDAV second sync no longer fails with "conflict persisted": `If-None-Match: *` is only used when creating the remote file; updates without a usable ETag overwrite after merge (and weak `W/` ETags are normalized for `If-Match`).

## [3.3.2] - 2026-07-31

### Fixed

- WebDAV Basic auth now uses UTF-8 (matching curl), so passwords with characters like ß or § work against hosts such as Hetzner Storage Box.

## [3.3.1] - 2026-07-31

### Added

- Progressive meal draft on Android: weigh and analyze ingredients one at a time, then log the combined meal (or add another item).
- Optional confirmed total portion weight during food entry clarification, so analysis can use a ground-truth gram amount.
- Desktop PWA layout at 900px+: left nav rail, wider content column, and centered sheets.
- PWA update toast to reload onto a new service-worker version without silently swapping mid-session (IndexedDB data kept).

### Fixed

- WebDAV sync URL normalization on Android and the PWA: missing scheme defaults to HTTPS; stacked schemes (e.g. `https://https://…`) are collapsed. Clearer URL hint for storage-box style hosts.

### Changed

- Food-logging accuracy docs and blog post updated with tiered input methods and revised benchmark metrics (maintainer tooling only; grounded entry remains off in shipping builds).

## [3.3.0] - 2026-07-29

### Changed

- Settings uses a compact hub with drill-down groups on Android and the PWA (Personal, Goals & Nutrition, App & Display, AI & Speech, Health/Data/Sync, About) for easier overview.

## [3.2.0] - 2026-07-28

### Added

- Optional user-hosted WebDAV sync between Android and the PWA (manual **Sync now**; API keys and food photos excluded).
- Photo food entry can decode a visible barcode and enrich AI analysis with Open Food Facts product context (Android and PWA).

## [3.1.3] - 2026-07-28

### Fixed

- Editing grams on a newly logged food (photo/text/voice review) now correctly rescales calories/protein/carbs/fat when saved: previously the on-screen preview updated live but the persisted diary entry kept the macros from the original serving size.
- The nutrition lock/unlock toggle on an already-saved diary entry now covers all macros and micronutrients (calories, protein, carbs, fat, fiber, and the "More Nutrition" fields), matching the new-entry review sheet. Previously only fiber was editable there.

## [3.1.2] - 2026-07-26

### Fixed

- Diary food-row swipe favorite and delete actions now use width-relative triggers, so they stay reachable on more screen sizes.

### Changed

- Maintainer tooling: ktlint in devenv, git commit-msg hooks, and F-Droid inclusion MR submit script targeting the existing fdroiddata MR.

## [3.1.1] - 2026-07-26

### Added

- Camera scale tip during food photo capture to help estimate portions more accurately (dismissible; remembered).

### Changed

- Clearer Active calorie / Activity Level copy (Health Connect, settings, PWA hint, calculation docs): Activity Level stays the everyday baseline when Add Active is on.

## [3.1.0] - 2026-07-25

### Added

- Opt-in **Portion size check (Beta)** for photo food entries: when the estimate looks uncertain, a Small / Regular / Large / Restaurant-size chip row appears; answering re-analyzes with that context (default off in Settings).
- Onboarding draft persistence so leaving mid-setup can resume later (Android).
- Accuracy documentation (`docs/ACCURACY.md`) and site copy explaining typed vs photo AI logging performance.

### Fixed

- Diary JSON import accepts legacy format version `1.0` (macros-only) as well as `1.1`, so older Fud AI / early NoFUD exports restore in Chompass.

### Changed

- PWA onboarding pace UI and service-worker shell cache bump; marketing site header/nav responsiveness and lightweight site shell on pages.

## [3.0.0] - 2026-07-24

**NoFUD is now Chompass** (chompass.app). New name, new fork-compass logo, same app, same maintainer, same license.

### Migration from NoFUD

- **Android:** the application ID changed from `org.codeberg.fitguy.nofud` to `app.chompass`, so Chompass installs as a _new app_. In NoFUD: Settings → Export (diary JSON + body metrics JSON). Install Chompass, then Settings → Import both files. Old NoFUD export files import unchanged. Uninstall NoFUD when done.
- **PWA:** the web app moved to `https://chompass.app/app/`. Browser storage does not carry across domains: export from the old PWA, import at the new address, then remove the old installation.
- Old `nofud://add-meal` and upstream `fudai://` share links continue to open in Chompass.

### Changed

- Application ID / package: `app.chompass`; project, themes, and resources renamed accordingly.
- New fork-compass launcher icon, PWA icons, and website logo (all 18 theme variants regenerated).
- Website and PWA hosted at `https://chompass.app/` (Codeberg Pages custom domain); Codeberg repo renamed to `fitguy/chompass`.
- Release APKs are now named `Chompass-fdroid-<version>*.apk`.
- Diary / body-metrics exports stamp `"app": "Chompass"`; importers on both platforms accept `chompass`, `nofud`, and `fud ai`.
- Primary meal-share deep link scheme is `chompass://` (`nofud://` and `fudai://` remain accepted for import).

## [2.0.0] - 2026-07-23

Major release: ships the **companion PWA** alongside Android, with shared export/formula contracts gated in release packaging. Android daily-driver UX is largely continuous with 1.14.x; Health Connect, widgets, notifications, on-device LLM, and full i18n remain Android-only. Grounded food entry stays WIP and disabled.

### Added

- Companion PWA at `chompass.app/app/`: diary, progress charts, manual/barcode/AI food entry, saved meals/recipes, copy-from-day / meal share, BYOK AI Coach, settings, and onboarding (data-compatible JSON with Android).
- Cross-app parity fixtures and JSON Schemas (`testdata/parity/`, `contracts/`) plus `release:check-parity` (PWA tests, typecheck, schema validation), also run inside `release:package`.
- AI API key validation during onboarding (Android and PWA).

### Changed

- Codeberg Pages deploy rsyncs the PWA into `/Chompass/app/` with the marketing site (`deploy_pages.sh` / `publish_release.sh`).
- Release asset management and distribution docs aligned with Codeberg quota policy (latest release, universal APK only).

## [1.14.10] - 2026-07-22

### Changed

- Regenerated launcher icons and in-app logos; default teal accent uses a deeper green-teal (`#006B5E`).

### Fixed

- About and Health Connect privacy / asset-credit links point at `docs/` paths after the maintainer-docs move.

## [1.14.9] - 2026-07-22

### Fixed

- Streak meal reminder no longer fires when today’s food diary already has entries (upstream #150).
- Copy-from-day stamps new entries with the current time and current meal instead of the source entry’s clock/meal (upstream #149).

## [1.14.8] - 2026-07-22

### Fixed

- Diary JSON import accepts format version 1.1 and restores micronutrients (Fud AI / Chompass exports after 1.14.7).

## [1.14.7] - 2026-07-22

### Added

- Activity level picker subtitles now include approximate daily step guides (upstream #141/#132).
- Diary export (JSON / CSV / Markdown) includes all stored micronutrients; export format version 1.1.
- Add-food sheet opens Recents, Frequent, or Favorites directly (upstream reuse-meal menu split).
- Health Connect privacy rationale activity for API ≤33 discovery (`HealthPermissionsRationaleActivity`).

### Changed

- Saved Meals Recents limited to last 30 days; Frequent to last 90 days (upstream rolling windows).
- AI read timeout: 30–600 s range; default 180 s applies to Ollama/Custom only (`AiHttp.clientForProvider`).
- Clear food log prunes orphaned image files instead of wiping the entire image cache.
- AI fallback provider is enabled by default for new installs / unset preference.
- Gemini model list updated (`gemini-3.6-flash`, `gemini-3.5-flash-lite`); Gemini fallback default is `gemini-3.5-flash-lite`; Gemini speech default is `gemini-3.6-flash`.
- Removed bundled exercise / muscle image assets (smaller APK).

### Fixed

- Saved Meals Recents / Frequent / Favorites no longer treat different servings of the same food as separate items. Re-logging with new grams, pieces, or units updates the template instead of stacking duplicates.
- Brand-new foods (scan, AI, manual, coach) that would collide on name are auto-renamed (`Name (2)`, …) so accidental collisions stay distinct from intentional re-logs.
- Logging from the review sheet no longer double-applies serving scale (could inflate calories when changing portion size).
- Anthropic responses with thinking blocks no longer fail parsing (#139).
- OpenRouter/OpenAI truncated or reasoning-only responses retry once with compact settings (#145).
- Ollama over HTTP on a LAN address works (cleartext permitted for user-supplied local endpoints).
- Orphaned food photo JPEGs from older builds are pruned safely at startup and after log edits.

## [1.14.6] - 2026-07-20

### Fixed

- Water tracking shows fl oz when using imperial units (home, widgets, add-food flows).
- AI API keys are trimmed on save and in request headers (fixes auth failures from pasted trailing newlines).
- Configurable AI read timeout in Settings (30–300 s, default 60 s).
- Max AI response tokens clamped to 256–8192.
- In-app camera preview matches the captured photo framing.
- Settings weekly goal pace shows correct lbs values in imperial mode.
- Undo snackbar after swipe-deleting a food entry.
- Home screen widgets time out stale DataStore reads instead of hanging on the loading spinner.
- Food log save finishes before clearing the draft (more durable if the app is killed mid-save).
- Less accidental day swipes and swipe-to-delete (higher gesture thresholds).

## [1.14.5] - 2026-07-20

### Changed

- Replace proprietary ML Kit barcode scanning with FOSS zxing-cpp (Apache-2.0). F-Droid and Codeberg builds now share the same on-device scanner and barcode tile.

## [1.14.4] - 2026-07-20

### Fixed

- F-Droid packaging: `-PreleaseAbi=arm64-v8a` now uses `ndk.abiFilters` with ABI splits disabled, so the APK is the plain `app-release-unsigned.apk` name (avoids F-Droid `output:` / “Failed to find any output apks”, and keeps native libs consistent for the scanner).

## [1.14.3] - 2026-07-20

### Fixed

- F-Droid build compatibility: remove Gradle foojay-resolver plugin (flagged by fdroid scanner); make ML Kit barcode optional via `-Pnofud.barcodeMlkit=false` (F-Droid builds hide the barcode tile).

## [1.14.2] - 2026-07-15

### Fixed

- On-device AI: the 1.14.1 memory guard for E4B photo analysis was accidentally blocking E2B photo analysis too. The preflight memory check and CPU/GPU backend split now only apply to E4B. E2B photo analysis works as before.

## [1.14.1] - 2026-07-15

### Fixed

- On-device AI: E4B photo analysis now runs text on CPU and vision on GPU. A memory preflight check shows an in-app message instead of letting the OS kill the app when free memory is too low. On-device images are downscaled to 1024px before vision inference.

## [1.14.0] - 2026-07-15

### Added

- **On-device AI (opt-in):** Settings → AI Provider → **On-Device (Private)** runs food text and photo analysis locally via Gemma 4 (E2B or E4B). Download the model once from Hugging Face (~2.4–3.4 GB); nothing you log is sent to a server. Automatic cloud fallback when Fallback Provider is enabled.
- Settings explains that on-device models are much smaller than cloud AI (Gemini, GPT, Claude, etc.) and often misread portions, brands, and photos.

### Changed

- On-device provider is now shown on supported devices (arm64/x86_64, 6 GB+ RAM).

## [1.13.0] - 2026-07-15

### Added

- Internal prep for on-device AI food analysis (Gemma 4 E2B-it). Runs fully on-device with automatic cloud fallback. Not enabled for any users yet; still behind an internal rollout flag until a second device is tested.

## [1.12.0] - 2026-07-14

### Added

- Recipes: multi-ingredient saved meals, created and edited via a dedicated recipe builder, with one-tap logging of every ingredient as its own diary entry
- Coach can propose logging food, weight, or water entries from chat; you confirm or discard before anything is saved
- Barcode lookup caching for faster repeat scans, including offline

### Changed

- Settings: removed the "What's New" section from About (changelog notes live on Codeberg releases instead)
- Food analysis prompts now prefer non-gram serving units where appropriate
- Wheel picker feedback matches Material3

## [1.11.0] - 2026-07-14

### Added

- Optional water tracking (off by default): quick-log from Home, daily goal, reminders, and a home-screen widget; stored locally only
- Customizable meal time boundaries in Settings (defaults match previous automatic breakfast/lunch/dinner/snack windows)
- Multi-photo meal capture: add up to 10 photos from camera or gallery before AI analysis
- Health Connect **Manage access** entry in Settings and onboarding to review permissions on Android 14+
- Configurable water quick-log presets for the Add food slider (ml or fl oz when using imperial units)

### Changed

- Home macro cards show grams remaining or over goal instead of a static goal subtitle
- Widget gauge labels scale down for long values so numbers do not crowd the ring
- Add food sheet: compact water slider (replaces large water tile grid)

## [1.10.0] - 2026-07-14

### Added

- Live progress while AI analyzes a food entry (preparing request, calling AI, reading result, inferring serving units)
- Fallback AI provider: when the primary provider fails (overload, rate limit, network), Chompass retries automatically with a configured fallback model

### Changed

- Home calorie gauge simplified: removed Net and Dual display modes; active calories use simpler labels in Static and Add Active modes
- Food photos downscaled before upload to AI providers (smaller payloads, faster analysis)

## [1.9.0] - 2026-07-14

### Added

- Serving unit inference settings (Settings → Food logging): choose grams-only, heuristic, or AI-inferred units, with customizable grams-per-unit heuristics per food category
- Loading indicators and disabled submit buttons while food entries are being saved, preventing duplicate submissions

### Changed

- Food diary stored in monthly buckets for faster add, update, and delete on large histories
- Home screen and food-entry code reorganized for faster UI
- Preferences and Health Connect code split into focused modules (no user-facing behavior change)

## [1.8.0] - 2026-07-09

### Added

- Import weight and body data from a file (Settings → Health &amp; Data): Chompass JSON/CSV exports, [openScale](https://github.com/oliexdev/openScale) CSV, and generic weight CSVs (MyFitnessPal / SparkyFitness style, kg or lb). Re-importing the same file is idempotent and never duplicates manual entries
- Export now covers weight, body-fat **and** body-measurement history, in either CSV or JSON
- Wellness card on the Progress tab: sleep, resting heart rate and hydration read from Health Connect (new Sleep, Resting Heart Rate and Hydration read permissions)
- Height now syncs to Health Connect (new Height write permission), so scales and other apps can use it
- Optional background sync (Settings → Health &amp; Data, **off by default**): checks Health Connect for new data every few hours even when Chompass is closed
- Nutrition calculation audit documentation ([`CALCULATION_METHODS.md`](CALCULATION_METHODS.md)) with formula register, scientific policy decisions, and release checklist
- Unit tests for BMR/TDEE, macro goals, keto carb heuristics, weight forecast, adaptive goals, and body-composition estimates
- Calculation Methods UI sections for weight forecast, adaptive goals, and tape-measure body metrics
- Golden scenario tests (`CalculationGoldenScenariosTest`) and shared `GoalFormulaReference` for AI prompt parity
- **System** accent theme (Android 12+): follows the device wallpaper / Material You palette; now the default in Settings → Appearance
- Dynamic launcher icon that matches your selected accent color
- Food entry thumbnails load off the UI thread; orphaned photos are removed when entries or favorites are deleted

### Changed

- Unified energy-balance constant to **7,700 kcal/kg** across goal pacing, forecasts, adaptive goals, and AI prompts (was 7,000 in goal math only; ~10% underestimate at 0.5 kg/week pace)
- Weight forecast uses **calendar-day intake averaging** when fewer than 50% of lookback days have food logs
- Observed weight trend now uses **Theil–Sen** robust regression instead of ordinary least squares
- AI goal prompts pull multiplier/protein constants from shared `GoalFormulaReference`
- Home calorie gauge **Add Active** and **Dual** modes now use your activity-level estimate (TDEE minus BMR) when Health Connect is unavailable; **Add Active** no longer double-counts activity when Health Connect is on (goal is split into sedentary base + today's burn)
- Home calorie gauge shows whether today's active burn is measured (Health Connect) or estimated, with breakdown labels and screen-reader text
- About screen attribution updated to Chompass by fitguy (fork of Fud AI)

## [1.7.0] - 2026-07-09

### Added

- Share photos into Chompass from the camera or gallery (system share sheet) to start an image food entry: up to two images, composed side-by-side like dual capture
- Activity card on the Progress tab: daily steps and exercise minutes from Health Connect (new Steps + Exercise read permissions; wearables via Gadgetbridge, Samsung Health, etc.)
- Live import of meals other apps log to Health Connect (incremental, deduplicated; own records are never echoed back)
- Health-ecosystem compatibility notes in README and Settings (Gadgetbridge, openScale, Samsung Health, Fitbit; all via Health Connect, no vendor SDKs)

### Fixed

- The floating "+" add button no longer sits underneath the bottom navigation bar
- Keto diet mode now reaches the AI goal calculation and meal advice prompts (previously only the Coach chat knew about it, so AI goals could contradict the app's keto carb target)
- AI responses (food names, coach replies, advice) follow the app's language instead of always answering in English

## [1.6.0] - 2026-07-08

### Added

- Optional glass blur effect with a settings toggle for frosted UI surfaces

### Changed

- Macro nutrient chips and color palette use Material theme colors across home and detail views
- Text input sheets use `FudGlassTextField` for the same glass styling
- UI components use `MaterialTheme` colors for consistent light/dark mode
- Release APK size cuts (debug symbols, native lib packaging, dependency metadata exclusions) for F-Droid and IzzyOnDroid compliance

## [1.5.1] - 2026-07-08

### Changed

- Publish both `play` and `fdroid` flavor APK assets on Codeberg releases (with `Chompass-play-*` and `Chompass-fdroid-*` filenames).

## [1.5.0] - 2026-07-08

### Added

- Bulk diary import for larger food-log datasets in one pass

### Changed

- Barcode scanning updates and smaller release APKs

### Fixed

- Import errors show plain messages during migration

## [1.4.0] - 2026-07-08

### Added

- Migration and export flow fixes

### Changed

- README install notes updated, including architecture-aware APK selection
- README feature list and package-size notes updated

## [1.3.0] - 2026-07-08

### Added

- Multi-architecture Android release packaging with dedicated APKs for `arm64-v8a`, `armeabi-v7a`, and `x86_64`
- Universal APK kept for users who want one download

### Changed

- Build/release pipeline emits ABI-targeted APKs for more devices
- Onboarding logo updates when the theme changes
- Docs updated for Android development and performance workflows

## [1.2.0] - 2026-07-08

### Added

- Android performance baseline capture workflow (`scripts/capture_android_perf_baseline.sh`, `docs/PERFORMANCE.md`)
- Pending food-input draft persistence to recover interrupted logging sessions
- Diet mode and keto-carb configuration support across onboarding, settings, and profile models

### Changed

- Progress charts use phased animations and loading states while data loads
- Progress data processing reorganized to reduce UI jank
- Home screen theming, shadows, and meal-section nutrient styling updated
- App/icon activity-alias theming fixed; install/distribution docs updated

### Fixed

- State restoration fixes in home/progress flows so in-flight input is not lost

## [1.1.0] - 2026-07-08

### Added

- Safety and medical guidance in onboarding and settings
- New food logging `AddFoodSheet` flow and camera capture fixes
- Codeberg release publishing helper script (`scripts/publish_release.sh`)

### Removed

- Legacy exercise data and related image assets

### Changed

- Food logging UX tweaks for photo and text input
- UI theme and component behavior fixes across key screens
- App icons/logos and localized strings updated
- Android development and release docs updated

## [1.0.0] - 2026-07-07

Initial public release of Chompass - an ad-free, privacy-focused Android fork of [Fud AI](https://github.com/aopv/fud-ai).

### Added

- Chompass branding, Codeberg home, and `chompass://` meal-share deep links
- Upstream MIT attribution (`NOTICE`, `ASSET_CREDITS.md`, About screen, README)
- Original Chompass launcher icon and splash logo (see [ASSET_CREDITS.md](ASSET_CREDITS.md))
- [PRIVACY.md](PRIVACY.md) documents local-first, no-ads data practices
- `scripts/optimize_exercise_images.py` and `assets/exercises/IMAGE_MANIFEST.json` for bundled exercise photos
- About screen link to [ASSET_CREDITS.md](ASSET_CREDITS.md); `assets/muscle/LICENSE` (MIT)

### Removed

- Google AdMob / `play-services-ads` dependency and banner ad UI from the Android app
- Upstream package ID `com.apoorvdarshan.calorietracker`
- Unused `muscle_icon_group_*.png` muscle-filter assets

### Changed

- Application ID -> `app.chompass`
- App name, user-facing strings, privacy copy, and share text
- Source home from GitHub to Codeberg
- Exercise photos: single-frame WebP derivatives (max 800 px edge, ~19 MB total vs ~94 MB JPEG) via `scripts/optimize_exercise_images.py`
- Splash logos regenerated at 512 px (`scripts/generate_icons.py`) instead of 2048 px

### Preserved from upstream

- AI food logging (photo, voice, text, barcode)
- Coach chat, workouts library, Health Connect sync
- Home-screen widgets, diary export (JSON / Markdown / CSV)
- Meal import from upstream Fud AI (`fudai://` links)
- 15-language localization
