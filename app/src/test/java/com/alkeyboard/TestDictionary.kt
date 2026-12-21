package com.alkeyboard

import com.alkeyboard.ime.WordDictionary
import java.io.File

/** The bundled word list, loaded straight from the module's assets folder. */
object TestDictionary {
    val dictionary: WordDictionary by lazy { File("src/main/assets/words_en.txt").inputStream().use(WordDictionary::parse) }
}
