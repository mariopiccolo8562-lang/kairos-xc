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

/**
 * 4.1.29: chi parla al pannello. Android chiude la schermata di prima DOPO aver aperto quella nuova. Passando dal lettore normale a VLC (o al
 * contrario, o tornando subito a un'anteprima) quella che si chiudeva diceva «non guarda niente» e toglieva le statistiche quando l'altra aveva
 * già detto che cosa si guardava: un film passato a VLC per il pannello non risultava in visione fino alla fine, e il posto sembrava libero.
 * Adesso chi apre prende la parola, e chi si chiude cancella solo se la parola è ancora sua. Logica pura (AnnuncioTest).
 */
class Voce {
    private var chi: Any? = null
    fun prende(c: Any) { chi = c }
    /** vero = parlava [c], o nessuno: si può dire «non guarda niente» */
    fun lascia(c: Any): Boolean { if (chi != null && chi !== c) return false; chi = null; return true }
}
