# Versioni

Una riga per versione, la più nuova in alto. È l'unico posto dove si scrivono
i numeri: da qui li leggono la build, l'aggiornamento dell'app e i tag.

- Terzo numero: correzioni e ritocchi. Secondo: novità vere. Primo: lo decide il proprietario.
- Il versionCode sale di uno a ogni APK pubblicato, non si riusa e non si abbassa.
- Le novità separate da `;` diventano l'elenco mostrato dall'app.
- L'ultima colonna serve solo per lo storico: vuota, il tag va sul commit di `master` che ha aggiunto la riga.

Fino alla 1.8.1 tutti gli APK si chiamavano "1.1.5": i nomi sono stati dati
dopo, i versionCode sono quelli veri.

| Versione | versionCode | Data | Novità | Commit |
|---|---|---|---|---|
| 1.8.2 | 100113 | 2027-01-02 | Tira giù la pagina principale per cercare aggiornamenti; Versioni numerate: la storia è in VERSIONI.md | |
| 1.8.1 | 100111 | 2027-01-02 | Pannello degli aggiornamenti dal colore più tenue; Informazioni sull'app, con il link a GitHub | bada883 |
| 1.8.0 | 100109 | 2027-01-02 | Prossima sveglia sotto l'orologio | 38a7485 |
| 1.7.0 | 100106 | 2026-12-30 | Pagina Disposizione: sposta e ridimensiona gli elementi trascinandoli; Slider con conferma, ripristino e frecce | e251b74 |
| 1.6.0 | 100093 | 2026-12-29 | Interruttore "Solo icone"; Brano di Now Playing; Animazione di ricarica; Aggiornamenti dall'app | 5975fe4 |
| 1.5.0 | 100059 | 2026-12-28 | Simbolo dell'impronta sull'AOD nero; Antiburn-in ogni 30 secondi e luminosità separata per le icone; Anteprime corrette, altezza separata per modalità | bf6829f |
| 1.4.0 | 100051 | 2026-12-28 | Orologi grandi in stile Pixel; Solo chat prioritarie, per app; Correzioni dal progetto originale | 3c67ea3 |
| 1.3.0 | 100039 | 2026-12-12 | Riquadro nelle Impostazioni rapide; Nascondi le icone vecchie o in modalità Concentrazione; Punto batteria sotto le icone; Icone sopra l'AOD di Essentials; Icone simulate per le prove | b4bc1bc |
| 1.2.0 | 100018 | 2026-12-09 | Icone sopra l'AOD di sistema; Nuove impostazioni in Jetpack Compose; Icona separata per ogni conversazione prioritaria | 3768c34 |
| 1.1.5 | 10105 | 2026-12-08 | Base di partenza: AoD di zoff99 | 3a99e06 |
