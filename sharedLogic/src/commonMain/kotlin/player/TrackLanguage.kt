package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

// why: video files name their languages with ISO 639-2, which gives some of them two codes (deu and ger), and no platform API lists both
private const val ISO_639_2 = """
    aaraa abkab afraf akaak albsq amham araar argan armhy asmas avaav aveae aymay azeaz bakba bambm baqeu belbe benbn bihbh bisbi bodbo bosbs
    brebr bulbg burmy catca cescs chach chece chizh chucu chvcv corkw cosco crecr cymcy czecs danda deude divdv dutnl dzodz ellel engen epoeo
    estet euseu eweee faofo fasfa fijfj finfi frafr frefr fryfy fulff geoka gerde glagd glega glggl glvgv greel grngn gujgu hatht hauha hebhe
    herhz hinhi hmoho hrvhr hunhu hyehy iboig iceis idoio iiiii ikuiu ileie inaia indid ipkik islis itait javjv jpnja kalkl kankn kasks katka
    kaukr kazkk khmkm kikki kinrw kirky komkv konkg korko kuakj kurku laolo latla lavlv limli linln litlt ltzlb lublu luglg macmk mahmh malml
    maomi marmr mayms mkdmk mlgmg mltmt molro monmn mrimi msams myamy nauna navnv nblnr ndend ndong nepne nldnl nnonn nobnb norno nyany ocioc
    ojioj orior ormom ossos panpa perfa plipi polpl porpt pusps quequ rohrm ronro rumro runrn rusru sagsg sansa sinsi slksk slosk slvsl smese
    smosm snasn sndsd somso sotst spaes sqisq srdsc srpsr sswss sunsu swasw swesv tahty tamta tattt telte tgktg tgltl thath tibbo tirti tonto
    tsntn tsots tuktk turtr twitw uigug ukruk urdur uzbuz venve vievi volvo welcy wlnwa wolwo xhoxh yidyi yoryo zhaza zhozh zulzu
"""

private const val LONG = 3

/** Each three-letter code with its two-letter one after it ("porpt"). */
private val SHORT: Map<String, String> = ISO_639_2.trim().split(Regex("\\s+")).associate { it.take(LONG) to it.drop(LONG) }

/** [tag] with a three-letter language as its two-letter code ("por-BR" is "pt-BR"), the one the app compares languages by; as it came when the language has none. */
public fun shortLanguage(tag: String): String {
    val language = tag.takeWhile { it.isLetter() }
    return SHORT[language.lowercase()]?.let { it + tag.drop(language.length) } ?: tag
}
