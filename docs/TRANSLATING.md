# Translating Selkie

English and German are complete. More than fifty other languages came with Seal, but most of their texts are
still missing. The app leaves a language out until half of its texts are there. You can finish one of them or add
a new one. A language is only a folder of texts, so you don't have to change any code for it.

## Adding or finishing a language

1. The English texts are in `app/src/main/res/values`, one file for each part of the app. Every other language
   has a folder next to it, for example `values-fr`, `values-pt-rBR` or `values-b+sr+Latn`. Android's
   documentation [explains the names](https://developer.android.com/guide/topics/resources/providing-resources#LocaleQualifier).
2. This prints what a language is still missing, sorted by file:

   ```sh
   ./gradlew -q :app:missingTexts --language fr
   ```

3. Put the texts into files with the same names in the folder of your language, between `<resources>` and
   `</resources>`, and translate them. If you are not sure about one, leave it out. The app then shows it in
   English.
4. Check your work:

   ```sh
   ./gradlew :app:testGenericDebugUnitTest --tests '*TranslationsTest'
   ```

Once half of the texts are there, the next build lists the language under Settings > Language and on Android's own
page for it. Until it is complete, Selkie shows how much of it is done.

You can also do all of this on GitHub. The check runs for every pull request.

## What to keep in mind

- Write what a native speaker would say on this page. The English sentence only shows what it is about, so yours
  can be built differently.
- Keep it as short as in English. Buttons and chips have room for a word or two.
- Talk to one person, and informally. German says "du".
- `%s` or `%1$d` stands for something that Selkie puts in. If the text itself doesn't say what that is, a comment
  above it does. All of them have to stay, but `%2$s` can come before `%1$s`.
- `<plurals>` need the forms that your language has. English gets by with `one` and `other`, Polish also needs
  `few` and `many`. Unicode has [a list](https://www.unicode.org/cldr/charts/latest/supplemental/language_plural_rules.html).
- An apostrophe is written `\'`, a new line `\n`, and a space where the line must not break `\u00A0`.
- Texts with `translatable="false"` are names. Leave them out.

## If you change texts in the code

- If a text gets another meaning, give it another name too. Otherwise the other languages keep saying what it used
  to mean.
- Never put a sentence together in the code, because the order of the words differs between languages. Use one text
  with placeholders.
- In English, every form of a plural has the number in it, also the one for 1. English stands in for languages that
  are not finished, and in some of them 21 takes the form of 1. If a single thing needs a sentence without a number,
  make it a text of its own (`add_image` and `add_images`).
- `joined()` turns a list into a line. Numbers, sizes and times come from `ui/text/Texts.kt`, which asks Android how
  the language writes them.
- Layouts have a start and an end, not a left and a right. Logs and commands always begin on the left
  (`TextStyle.code()` and `codeBlock()`).
- The debug build has two languages that nobody speaks. `en-XA` puts accents on all letters and makes every text
  longer, so whatever looks normal in it can't be translated yet. `ar-XB` runs from right to left.
  `MirroredScreenshots` takes its pictures in it.
