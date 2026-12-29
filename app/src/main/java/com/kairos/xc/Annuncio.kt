package com.kairos.xc

/**
 * 4.1.29: che cosa si dice al pannello della visione in corso. Prima, quando il lettore si arrendeva e restava una scritta («Canale non
 * disponibile», «Il canale non risponde», «Collegamento rifiutato»…), i battiti continuavano a dire «sta guardando» finché il cliente non
 * usciva: nel pannello risultava collegato davanti a una scritta, e con un limite di visioni teneva occupato un posto. Adesso:
 *  - ci si arrende ([basta]): si dice «non guarda niente»;
 *  - l'immagine torna, da sola o con OK ([riparte]): si ridice quello che si stava guardando;
 *  - un titolo che arriva mentre c'è la scritta (la guida TV, il sì del pannello in ritardo) si tiene da parte ([dice]).
 * Logica pura (AnnuncioTest).
 */
class Annuncio<T : Any> {
    private var last: T? = null
    /** ci si è arresi e al pannello si è detto «non guarda niente» */
    var zitto = false
        private set

    /** si guarda [w]: ritorna quello da dire adesso, o null se il lettore si è arreso ([arreso]) e si dirà quando l'immagine torna */
    fun dice(w: T, arreso: Boolean = zitto): T? { last = w; if (arreso) { zitto = true; return null }; zitto = false; return w }

    /** il lettore si arrende: vero la prima volta, quando va detto al pannello */
    fun basta(): Boolean { val nuovo = !zitto; zitto = true; return nuovo }

    /** l'immagine c'è: ritorna quello da ridire, o null se il pannello lo sa già */
    fun riparte(): T? { if (!zitto) return null; zitto = false; return last }

    /** il cliente sceglie altro: quello di prima non si ridice */
    fun nuovo() { last = null; zitto = false }
}
