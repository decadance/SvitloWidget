package app.svitlograf

internal fun operatorSite(region: String): String? = Dtek.Site.of(region)?.page ?: when (region) {
    "dnipro-cek" -> "https://cek.dp.ua/index.php/cpojivaham/pobutovi-spozhyvachi/cpysky-adres-na-vidklyuchennya-elektroenerhiyi"
    "vinnitska-oblast" -> "https://www.voe.com.ua/disconnection/detailed"
    Volyn.ID -> "https://energy.volyn.ua/spozhyvacham/perervy-u-elektropostachanni/hrafik-vidkliuchen/"
    "zhytomyrska-oblast" -> "https://www.ztoe.com.ua/unhooking-search.php"
    "zakarpatska-oblast" -> "https://zakarpat.energy/customers/break-in-electricity-supply/schedule/"
    "zaporizka-oblast" -> "https://www.zoe.com.ua/графіки-погодинних-стабілізаційних/"
    "lvivska-oblast" -> "https://poweroff.loe.lviv.ua/"
    "poltavska-oblast" -> "https://www.poe.pl.ua/disconnection/hrafik-pohodynnoho-vidkliuchennia-elektroenerhii/"
    "ivano-frankivska-oblast" -> "https://oe.if.ua/uk/emergency_shutdowns"
    "rivnenska-oblast" -> "https://www.roe.vsei.ua/disconnections"
    "ternopilska-oblast" -> "https://www.toe.com.ua/"
    "kharkivska-oblast" -> "https://www.oblenergo.kharkov.ua/getinfoingao"
    "khmelnytska-oblast" -> "https://hoe.com.ua/page/informatsija-vidkljuchennja"
    "cherkaska-oblast" -> "https://cherkasyoblenergo.com/off"
    "chernivetska-oblast" -> "https://oblenergo.cv.ua/shutdowns/"
    "chernihivska-oblast" -> "https://chernihivoblenergo.com.ua/blackouts"
    else -> null
}
