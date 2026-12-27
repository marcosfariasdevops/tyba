package io.gitlab.marcosfariasdev.tyba.sharedui.telegram

/** The calling codes and the countries that use each ("44 GB GG IM JE"), where a number is dialled with a 0 inside the country and without it from abroad. */
private val WITH_A_ZERO = listOf(
    "20 EG, 27 ZA, 31 NL, 32 BE, 33 FR, 40 RO, 41 CH, 43 AT, 44 GB GG IM JE, 46 SE, 49 DE, 51 PE, 53 CU, 54 AR, 55 BR, 57 CO, 58 VE, 60 MY, 61 AU CC CX",
    "62 ID, 63 PH, 64 NZ, 66 TH, 81 JP, 82 KR, 84 VN, 86 CN, 90 TR, 91 IN, 92 PK, 93 AF, 94 LK, 95 MM, 98 IR, 211 SS, 212 MA EH, 213 DZ, 218 LY, 231 LR",
    "232 SL, 233 GH, 234 NG, 243 CD, 249 SD, 250 RW, 251 ET, 252 SO, 254 KE, 255 TZ, 256 UG, 260 ZM, 261 MG, 262 RE YT, 263 ZW, 264 NA, 265 MW, 291 ER",
    "353 IE, 355 AL, 358 FI AX, 359 BG, 370 LT, 373 MD, 374 AM, 377 MC, 380 UA, 381 RS, 382 ME, 383 XK, 385 HR, 386 SI, 387 BA, 389 MK, 421 SK, 423 LI",
    "508 PM, 590 GP BL MF, 591 BO, 593 EC, 594 GF, 595 PY, 596 MQ, 598 UY, 686 KI, 850 KP, 855 KH, 856 LA, 880 BD, 886 TW, 961 LB, 962 JO, 963 SY, 964 IQ",
    "966 SA, 967 YE, 970 PS, 971 AE, 972 IL, 976 MN, 977 NP, 994 AZ, 995 GE, 996 KG",
)

/** The other calling codes, where a leading 0 belongs to the number or is never dialled. */
private val AS_WRITTEN = listOf(
    "1 US AG AI AS BB BM BS CA DM DO GD GU JM KN KY LC MP MS PR SX TC TT VC VG VI, 7 RU KZ, 30 GR, 34 ES, 36 HU, 39 IT VA, 45 DK, 47 NO SJ, 48 PL, 52 MX",
    "56 CL, 65 SG, 216 TN, 220 GM, 221 SN, 222 MR, 223 ML, 224 GN, 225 CI, 226 BF, 227 NE, 228 TG, 229 BJ, 230 MU, 235 TD, 236 CF, 237 CM, 238 CV, 239 ST",
    "240 GQ, 241 GA, 242 CG, 244 AO, 245 GW, 246 IO, 247 AC, 248 SC, 253 DJ, 257 BI, 258 MZ, 266 LS, 267 BW, 268 SZ, 269 KM, 290 SH TA, 297 AW, 298 FO",
    "299 GL, 350 GI, 351 PT, 352 LU, 354 IS, 356 MT, 357 CY, 371 LV, 372 EE, 375 BY, 376 AD, 378 SM, 420 CZ, 500 FK, 501 BZ, 502 GT, 503 SV, 504 HN, 505 NI",
    "506 CR, 507 PA, 509 HT, 592 GY, 597 SR, 599 CW BQ, 670 TL, 672 NF, 673 BN, 674 NR, 675 PG, 676 TO, 677 SB, 678 VU, 679 FJ, 680 PW, 681 WF, 682 CK",
    "683 NU, 685 WS, 687 NC, 688 TV, 689 PF, 690 TK, 691 FM, 692 MH, 852 HK, 853 MO, 960 MV, 965 KW, 968 OM, 973 BH, 974 QA, 975 BT, 992 TJ, 993 TM, 998 UZ",
)

private fun List<String>.codes(): Map<String, String> = flatMap { it.split(", ") }.flatMap { group -> group.split(' ').let { words -> words.drop(1).map { it to words.first() } } }.toMap()

private val zeroCodes = WITH_A_ZERO.codes()
private val callingCodes = zeroCodes + AS_WRITTEN.codes()

/** The calling code of a country (ISO 3166), or null for one without its own. */
internal fun callingCode(region: String?): String? = callingCodes[region]

/** [phone] as Telegram takes it, "+" and digits: one written with its own code (+ or 00) goes as it is, any other gets [region]'s. Null while it cannot be a number. */
internal fun internationalNumber(region: String?, phone: String): String? {
    val written = phone.trim()
    val digits = written.filter { it.isDigit() }
    val whole = when {
        written.startsWith('+') -> digits
        digits.startsWith("00") -> digits.drop(2)
        region in zeroCodes -> zeroCodes.getValue(checkNotNull(region)) + digits.removePrefix("0")
        else -> callingCode(region)?.plus(digits)
    }
    return whole?.takeIf { it.length in NUMBER_LENGTH }?.let { "+$it" }
}

// why: E.164 allows 15 digits with the calling code, and no country has numbers shorter than this with it
private val NUMBER_LENGTH = 7..15
