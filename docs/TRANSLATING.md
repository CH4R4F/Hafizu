# Translating

Text is in `app/src/main/res/values*/strings.xml`. English is in `values`.

| Language | Folder |
| --- | --- |
| Arabic | `values-ar` |
| Bengali | `values-bn` |
| French | `values-fr` |
| Indonesian | `values-in` (Android's name for `id`) |
| Malay | `values-ms` |
| Turkish | `values-tr` |
| Urdu | `values-ur` |

- Keep placeholders such as `%1$s`. Their order may change.
- Use short, warm, everyday words. Speak to one person.
- Use the words Muslims use in that language for prayer names and terms.
- Do not translate an ayah or hadith yourself. Use a published translation, and name it in the pull request.

**Adding a language:** add its folder, its line in `res/xml/locales.xml`, its entry in `LANGUAGES` in `Text.kt`, and its
translations in `res/raw/quotes.json`. Then run the tests and look at the pictures in `app/build/screens`.

Store text is in `fastlane/metadata/android`.
