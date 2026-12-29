# Translating Selkie

English and German are complete. More than fifty other languages came with Seal, but most of their
texts are still missing. The app leaves a language out until half of its texts are there. You can
finish one of them or add a new one. A language is only a folder with texts, nothing in the code has
to change for it.

## Adding or finishing a language

1. The English texts are in `app/src/main/res/values`, one file for each part of the app. A language
   has a folder beside it, for example `values-fr`, `values-pt-rBR` or `values-b+sr+Latn`. Android's
   documentation [explains the names](https://developer.android.com/guide/topics/resources/providing-resources#LocaleQualifier).
2. This prints what a language does not have yet, sorted by files:

   ```sh
   ./gradlew -q :app:missingTexts --language fr
   ```

3. Put the texts into files with the same names in the folder of the language, between `<resources>`
   and `</resources>`, and translate them. If you are not sure about one, leave it out. The app then
   shows it in English.
4. Check your work:

   ```sh
   ./gradlew :app:testGenericDebugUnitTest --tests '*TranslationsTest'
   ```

As soon as half of the texts are there, the next build has the language under Settings > Language and
on Android's own page for it. Until it is complete, Selkie shows how much there is.

You can also do all of this on GitHub. The check runs for every pull request.

## What to keep in mind

- Write what somebody would say who speaks the language and has this page in front of them. The
  English sentence only shows what it is about, so yours can be built in another way.
- Keep it as short as in English. Buttons and chips have room for a word or two.
- Talk to one person, and not formally. German says "du".
- `%s` or `%1$d` stands for something that Selkie puts in. If the text itself does not say what that is,
  a comment above does. All of them have to stay, but `%2$s` can come before `%1$s`.
- `<plurals>` need the forms that your language has. English gets by with `one` and `other`, Polish
  also needs `few` and `many`. Unicode has [a list](https://www.unicode.org/cldr/charts/latest/supplemental/language_plural_rules.html).
- An apostrophe is written `\'`, a new line `\n`, and a space where no line may end `\u00A0`.
- What has `translatable="false"` is a name and stays out.

## If you change texts in the code

- A text that gets another meaning gets another name as well. Otherwise the other languages go on
  saying what it meant before.
- Sentences are never put together in the code, because the order of the words is not the same
  everywhere. Use one text with placeholders.
- In English, every form of a plural has the number in it, also the one for 1. English stands in for
  the languages that are not finished, and in some of them 21 takes the form of 1. If a single thing
  needs a sentence without a number, that is a text of its own (`add_image` and `add_images`).
- `joined()` makes a line out of a list. Numbers, sizes and times come from `ui/text/Texts.kt`, which
  asks Android how the language writes them.
- Layouts know a start and an end, not left and right. Logs and commands always begin at the left
  (`TextStyle.code()` and `codeBlock()`).
- The debug build has two languages that nobody speaks. `en-XA` puts accents on all letters and makes
  every text longer, so what looks normal in it cannot be translated yet. `ar-XB` runs from right to
  left. `MirroredScreenshots` takes its pictures in it.
