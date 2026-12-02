package com.jurisgames.cada.ui

import java.util.Locale

/**
 * The app's words in the device's language: English, or Spanish (Latin American, "vos") when the device is set to
 * Spanish. Each English text is its own key; anything not in [ES] stays English. Placeholders are `{name}`.
 * The choice is made once at start; `-Dkt.lang=es|en` overrides it (tests).
 */
object Lang {
    @Volatile var spanish: Boolean = pick()

    fun pick(): Boolean = (System.getProperty("kt.lang")?.takeIf { it.isNotEmpty() } ?: Locale.getDefault().language) == "es"

    /** For day and month names. */
    val locale: Locale get() = if (spanish) Locale.forLanguageTag("es-419") else Locale.ENGLISH
}

fun tr(en: String): String = if (Lang.spanish) ES[en] ?: en else en

fun tr(en: String, vararg args: Pair<String, Any?>): String {
    var s = tr(en)
    for ((k, v) in args) s = s.replace("{$k}", v.toString())
    return s
}

/**
 * What an error says to the person: the engine's own words only when they are a known, worded message (a key of
 * [ES]), else [fallback], which says what to do next. Raw engine text never reaches the screen (cold UX review U-T10).
 */
fun userError(e: Throwable?, fallback: String): String {
    // The engine's own text (the generated exception's `message` is "msg=…", which matched no key before).
    val m = ((e as? com.jurisgames.cada.core.KtException.Failed)?.msg ?: e?.message)?.trim()
    // U-S10: an engine message is never shown as is (English showed the raw text); it names the real menu item.
    CORE_WORDS[m]?.let { return tr(it) }
    // U-C8 (Ciclo review, general): nothing else the engine says is shown; the fallback says what to do next.
    // Not kept for Diagnostics: its export promises no user content, and a raw error may quote some.
    return fallback
}

/** The engine's messages that reach people, in the app's own words (the keys are the engine's text). */
val CORE_WORDS: Map<String?, String> = mapOf(
    "someone already joined, so it stays shared" to "Someone already joined, so it stays shared.", // built: the engine's message (unshare_list), matched in userError
    "not a backup file" to "This isn't a Cada backup file.", // built: the engine's message, matched in userError
    "wrong backup password" to "Wrong backup password.",
    "password too short" to "The password is too short.", // built: the engine's message, matched in userError
    "no link code found for these words: check them, or it may have expired" to "No link code has these words. Check them; a code also stops working after a while.", // built: the engine's message, matched in userError
    "This is a device link code, not an invite. Open ☰ › Enter a link code." to "This is a device link code, not an invite. Open ☰ › Enter a link code.",
    "This is an invite to a home, not a device link. Open ☰ › Join a shared home." to "This is an invite to a home, not a device link. Open ☰ › Join a shared home.",
    "This isn't a Cada backup file." to "This isn't a Cada backup file.",
)

/** Day and month names without the trailing dot some languages put on short forms ("vie." -> "vie"). */
fun shortName(s: String): String = s.replace(".", "")

/** The other device's account summary ("Ana's phone · 2 lists (Groceries, Chores)") is made in its language. */
fun trSummary(s: String): String {
    // an older Cada on the other device still says "lists" (U-K9)
    val en = s.replace("no lists yet", "no homes yet").replace(Regex("""\b1 list \("""), "1 home (").replace(Regex("""\b(\d+) lists \("""), "$1 homes (")
    return if (!Lang.spanish) en else en
        .replace("no homes yet", "todavía sin casas")
        .replace(Regex("""\b1 home \("""), "1 casa (")
        .replace(Regex("""\b(\d+) homes \("""), "$1 casas (")
        .replace("a device", "un dispositivo")
}

val ES: Map<String, String> = mapOf(
    "1 entry could not be read (made by a different app) and counts nowhere" to "1 registro no se pudo leer (lo hizo otra app) y no cuenta en ningún lado",
    "Open Cada to see it" to "Abrí Cada para verlo",
    "Wrong backup password." to "La contraseña de la copia no es correcta.",
    "The password is too short." to "La contraseña es muy corta.",
    "No link code has these words. Check them; a code also stops working after a while." to "Ningún código de vínculo tiene esas palabras. Revisalas; un código también deja de funcionar después de un tiempo.",
    "{who} joined {list}, let in by {by}'s invite" to "{who} se unió a {list}, con la invitación de {by}",
    "{who} joined {list}" to "{who} se unió a {list}",
    "A new device" to "Un dispositivo nuevo",
    "Save a backup file" to "Guardar un archivo de copia",
    "Export for a spreadsheet (CSV, not encrypted)" to "Exportar para una planilla (CSV, sin cifrar)",
    "Backup saved" to "Copia guardada",
    "Couldn't save the backup" to "No se pudo guardar la copia",
    "Not a Cada file" to "No es un archivo de Cada",
    "Tell me when someone logs something" to "Avisarme cuando alguien anota algo",
    "Or" to "O",
    "Undo someone's changes…" to "Deshacer cambios de alguien…",
    "Invite made. Waiting for someone to join." to "Invitación creada. Esperando que alguien se una.",
    "Show invite" to "Ver invitación",
    "Stop sharing" to "Dejar de compartir",
    "{name} is on this device only again. The invite no longer opens it." to "{name}: otra vez solo en este dispositivo. La invitación ya no la abre.",
    "Couldn't stop sharing" to "No se pudo dejar de compartir",
    "Someone already joined, so it stays shared." to "Alguien ya se unió, así que se sigue compartiendo.",
    "Delete {name} for everyone?" to "¿Borrar {name} para todos?",
    "Delete for everyone" to "Borrar para todos",
    "Someone" to "Alguien",
    "OK" to "OK",
    "This isn't a Cada backup file." to "No es un archivo de copia de Cada.",
    "Deleted {name} for everyone in it" to "Borraste {name} para todos los que lo usan",
    "Light or dark" to "Claro u oscuro",
    "Same as the system" to "Igual que el sistema",
    "Light" to "Claro",
    "Dark" to "Oscuro",
    "Advanced" to "Avanzado",
    "Lets this device pass along encrypted updates for other Cada users. It can't read them. Uses some data and battery." to "Deja que este dispositivo pase actualizaciones cifradas de otras personas que usan Cada. No las puede leer. Usa algo de datos y batería.",
    "When on, other Cada users whose devices can't reach each other directly can connect through this computer. Everything stays encrypted." to "Si está activado, otras personas que usan Cada y cuyos dispositivos no se alcanzan directamente pueden conectarse a través de esta computadora. Todo sigue cifrado.",
    "Not sent yet: your newest changes are only on this device." to "Sin enviar: tus últimos cambios solo están en este dispositivo.",
    "the others last synced {when}" to "los demás sincronizaron por última vez {when}",
    "the others haven't synced yet" to "los demás todavía no sincronizaron",
    "Sent" to "Enviado",
    "This is a device link code, not an invite. Open ☰ › Enter a link code." to "Esto es un código para vincular un dispositivo, no una invitación. Abrí ☰ › Escribir un código para vincular.",
    "Undo recent changes" to "Deshacer cambios recientes",
    "Last hour" to "Última hora",
    "Last day" to "Último día",
    "Last 3 days" to "Últimos 3 días",
    "Last 30 days" to "Últimos 30 días",
    "Free and open source. No ads, no account." to "Gratis y de código abierto. Sin anuncios, sin cuenta.",
    "Source code" to "Código fuente",
    "Privacy" to "Privacidad",
    "Couldn't save. Try again." to "No se pudo guardar. Probá de nuevo.",
    "Backup password" to "Contraseña de la copia",
    "Change backup password" to "Cambiar la contraseña de la copia",
    "Backups will need this password to open, also on a new phone. If you forget it, they can't be opened." to "Las copias van a pedir esta contraseña para abrirse, también en un teléfono nuevo. Si la olvidás, no se pueden abrir.",
    "Password" to "Contraseña",
    "Repeat it" to "Repetila",
    "At least {n} characters" to "Al menos {n} caracteres",
    "The passwords don't match" to "Las contraseñas no coinciden",
    "Remove password" to "Quitar la contraseña",
    "Your backup has a password" to "Tu copia tiene contraseña",
    "That password doesn't open this backup." to "Esa contraseña no abre esta copia.",
    "Restore" to "Restaurar",
    "Change it" to "Cambiarla",
    "Set one" to "Poner una",
    // lists and tasks
    "Menu" to "Menú",
    "More" to "Más",
    "Add" to "Agregar",
    "Done" to "Listo",
    "Delete" to "Borrar",
    "Undo" to "Deshacer",
    "Close" to "Cerrar",
    "Cancel" to "Cancelar",
    "Save" to "Guardar",
    "Create" to "Crear",
    "Name" to "Nombre",
    "Next" to "Siguiente",
    "Remove" to "Quitar",
    "Deleted {name}" to "Se borró {name}",
    "Couldn't share" to "No se pudo compartir",
    "Rename" to "Cambiar nombre",
    "Rename room" to "Cambiar el nombre del lugar",
    "Renamed {old} to {new}" to "{old} ahora se llama {new}",
    "Color and icon" to "Color e ícono",
    "Shared with " to "Compartido con ",
    "Invite" to "Invitar",
    "Invite someone" to "Invitar a alguien",
    "Share" to "Compartir",
    "Share…" to "Compartir…",
    "Today" to "Hoy",
    "Yesterday" to "Ayer",

    // details

    // appearance and settings
    "{name} (you)" to "{name} (vos)",
    "More colors…" to "Más colores…",
    "Grey" to "Gris", "Red" to "Rojo", "Orange" to "Naranja", "Yellow" to "Amarillo", "Green" to "Verde",
    "Teal" to "Verde azulado", "Blue" to "Azul", "Purple" to "Violeta", "Pink" to "Rosa",
    "Soft" to "Suave",
    "Normal" to "Normal",
    "Vivid" to "Intenso",
    "None" to "Ninguno",
    "Settings" to "Ajustes",
    "Sync in the background" to "Sincronizar en segundo plano",
    "Help others sync" to "Ayudar a otros a sincronizar",
    "On Wi-Fi while charging (and on Wi-Fi while open)" to "Con Wi-Fi mientras carga (y con Wi-Fi con la app abierta)",
    "On Wi-Fi while the app is open" to "Con Wi-Fi con la app abierta",
    "On" to "Siempre",
    "Off" to "Nunca",
    "Relay connections for others" to "Pasar conexiones de otros",
    "Start with computer" to "Abrir al iniciar la computadora",
    "Appearance" to "Apariencia",
    "Use wallpaper colors" to "Usar los colores del fondo de pantalla",
    "Thanks! Your message was sent." to "¡Gracias! Tu mensaje se envió.",
    "Version {v}" to "Versión {v}",
    "Diagnostics" to "Diagnóstico",
    "Export log" to "Exportar registro",
    "Copied" to "Copiado",

    // feedback
    "Send feedback" to "Enviar comentarios",
    "See what's sent" to "Ver qué se envía",
    "Hide what's sent" to "Ocultar qué se envía",
    "Something isn't working" to "Algo no funciona",
    "An idea" to "Una idea",
    "Something else" to "Otra cosa",
    "Too many reports from this network today. Please try again tomorrow, or write to hello@jurisgames.com." to
        "Demasiados mensajes desde esta red hoy. Probá de nuevo mañana o escribí a hello@jurisgames.com.",
    "That email doesn't look right." to "Ese email no parece correcto.",
    "The technical details are too big. Untick them and send again." to "Los detalles técnicos son demasiado grandes. Destildalos y enviá de nuevo.",
    "It couldn't be sent. Check your connection and try again, or write to hello@jurisgames.com." to
        "No se pudo enviar. Revisá la conexión y probá de nuevo, o escribí a hello@jurisgames.com.",
    "Write a few words first." to "Escribí algunas palabras primero.",
    "Sending…" to "Enviando…",
    "Send" to "Enviar",
    "It goes to the person who makes this app. Thanks for helping!" to "Le llega a quien hace esta app. ¡Gracias por ayudar!",
    "What happened, or what would make it better?" to "¿Qué pasó, o qué la haría mejor?",
    "Your email, if you'd like an answer (optional)" to "Tu email, si querés una respuesta (opcional)",
    "Include technical details" to "Incluir detalles técnicos",

    // sharing, joining, linking devices
    "Join a shared list" to "Unirme a una lista compartida",
    "Join" to "Unirme",
    "Enter the code" to "Escribí el código",
    "Paste" to "Pegar",
    "or scan a QR code" to "o escaneá un código QR",
    "This can take a minute, keep the app open" to "Puede tardar un minuto, dejá la app abierta",
    "Not found yet. You can close this: the app keeps looking and tells you when you're in." to
        "Todavía no apareció. Podés cerrar esto: la app sigue buscando y te avisa cuando entres.",
    "You're in: {group}" to "Entraste: {group}",
    "Asked to join {group} (from {who}). You're let in as soon as they're online." to
        "Pediste entrar a {group} (de {who}). Entrás apenas esa persona esté conectada.",
    "That code didn't work. Check it with the person who sent it." to "Ese código no funcionó. Revisalo con quien te lo mandó.",
    "Invite to {name}" to "Invitar a {name}",
    "Your name" to "Tu nombre",
    "Linking: this device joins your other one as soon as it's online" to "Vinculando: este dispositivo se une al otro apenas esté conectado",
    "Update" to "Actualizar",
    "A newer version is available to use certain features" to "Hay una versión nueva para usar algunas funciones",
    "Version {v} is available" to "Ya está la versión {v}",
    "New device linked: {name}" to "Nuevo dispositivo vinculado: {name}",
    "a device" to "un dispositivo",
    "Remove it" to "Quitarlo",
    "Keep it" to "Dejarlo",
    "Link copied" to "Enlace copiado",
    "Copy link" to "Copiar enlace",
    "Or send them this code" to "O mandales este código",
    "Code copied" to "Código copiado",
    "Copy code" to "Copiar código",
    "Hide QR code" to "Ocultar código QR",
    "Show QR code" to "Mostrar código QR",
    "Works until {date}" to "Sirve hasta el {date}",
    "Looking…" to "Buscando…",
    "It calls itself “{name}” ({summary})" to "Se llama a sí mismo “{name}” ({summary})",
    "For safety, a device is linked only with the code shown on your other device: type it or scan it here." to
        "Por seguridad, un dispositivo se vincula solo con el código que muestra tu otro dispositivo: escribilo o escanealo acá.",
    "That code didn't work. Check it on your other device." to "Ese código no funcionó. Revisalo en tu otro dispositivo.",
    "Linking: this device joins as soon as your other one is online" to "Vinculando: este dispositivo se une apenas el otro esté conectado",
    "Couldn't link. Try again." to "No se pudo vincular. Probá de nuevo.",
    "Link" to "Vincular",
    "Code or link from your other device" to "Código o enlace de tu otro dispositivo",
    "Scan QR code" to "Escanear código QR",
    // messages from the core

    // undo someone's changes
    "Undo someone's changes" to "Deshacer los cambios de alguien",
    "Whose changes?" to "¿Cambios de quién?",
    "Made in…" to "Hechos en…",
    "day" to "el último día",
    "Nothing to undo" to "No hay nada para deshacer",
    "Put back {n} change" to "Se deshizo {n} cambio",
    "Put back {n} changes" to "Se deshicieron {n} cambios",
    "Couldn't undo" to "No se pudo deshacer",

    // phone and computer
    "Changes by others" to "Cambios de otros",
    "Joining" to "Uniéndote",
    "You're in {group}" to "Entraste en {group}",
    "Couldn't find that invite" to "No se encontró esa invitación",
    "Check the code with the person who sent it, or ask for a new one." to "Revisá el código con quien te lo mandó, o pedí uno nuevo.",
    "joined" to "se unió",
    " and " to " y ",
    "Couldn't read that image" to "No se pudo leer esa imagen",
    "Imported {name}" to "Se importó {name}",
    "Restore failed" to "No se pudo restaurar",
    "Share invite" to "Compartir invitación",
    "Export {name}" to "Exportar {name}",
    "Updates only while the app is open" to "Solo se actualiza con la app abierta",
    "Battery settings" to "Ajustes de batería",
    "Not now" to "Ahora no",
    "Reminders" to "Recordatorios",
    "Sync now" to "Sincronizar ahora",
    "Quit" to "Salir",
    "Add an image" to "Agregar una imagen",
    "Restore from a backup file" to "Restaurar desde un archivo de copia",
    // budgets (Cada)
    "Edit" to "Editar",
    "{n} entries could not be read (made by a different app) and count nowhere" to "{n} registros no se pudieron leer (los hizo otra app) y no cuentan en ningún lado",
    "Later" to "Después",
    "Start" to "Empezar",
    "Open Cada" to "Abrir Cada",
    // theme names come from the core (appearance.rs) and are shown with tr(t.name)
    "Default" to "Predeterminado", // built: theme name from the core
    "Forest" to "Bosque", // built: theme name from the core
    "Ocean" to "Océano", // built: theme name from the core
    "Sunset" to "Atardecer", // built: theme name from the core
    "Paper" to "Papel", // built: theme name from the core
    // ---- Cada (46b) ----
    "Cada" to "Cada",
    "My home" to "Mi casa",
    "Homes" to "Casas",
    "New home" to "Casa nueva",
    "Rename home" to "Cambiar el nombre de la casa",
    "Delete home" to "Borrar casa",
    "Join a shared home" to "Unirme a una casa compartida",
    "Join someone's home" to "Unirme a la casa de alguien",
    "Finding the home…" to "Buscando la casa…",
    "Its homes are on this phone now." to "Sus casas ya están en este teléfono.",
    "Please update to keep using shared homes: {v}" to "Actualizá para seguir usando casas compartidas: {v}",
    "Restored from a backup: {n} of your homes are back" to "Restaurado desde una copia: volvieron {n} de tus casas",
    "; shared homes open for editing once someone in them is online" to "; las compartidas se pueden editar cuando alguien de ellas esté conectado",
    "Your previous device can still see {n} shared home. Lost or stolen?" to "Tu dispositivo anterior todavía puede ver {n} casa compartida. ¿Se perdió o te lo robaron?",
    "Your previous device can still see {n} shared homes. Lost or stolen?" to "Tu dispositivo anterior todavía puede ver {n} casas compartidas. ¿Se perdió o te lo robaron?",
    ". The home on this device is added to them." to ". La casa de este dispositivo se suma a ellos.",
    ". The {n} homes on this device are added to them." to ". Las {n} casas de este dispositivo se suman a ellos.",
    "Anyone with this link or code can open this home and join, until it expires. Share it only with the people you invite." to "Cualquiera con este enlace o código puede abrir esta casa y unirse, hasta que venza. Compartilo solo con las personas que invitás.",
    "Linking gives that device everything: all the homes on this device, and a place in every home you share. Only go on if you made this code yourself on your other device." to "Vincular le da todo a ese dispositivo: todas las casas de este dispositivo y un lugar en cada casa que compartís. Seguí solo si hiciste este código vos en tu otro dispositivo.",
    "This phone is stopping Cada from syncing in the background, so shared homes and your other devices only update while the app is open. To fix it, allow background activity for Cada in its battery settings." to "Este teléfono no deja que Cada sincronice en segundo plano, así que las casas compartidas y tus otros dispositivos solo se actualizan con la app abierta. Para arreglarlo, permití la actividad en segundo plano de Cada en los ajustes de batería.",
    "Sync state, relays, storage sizes, app version and system. Never your home, entries or names." to "Estado de sincronización, relays, tamaños, versión de la app y sistema. Nunca tu casa, tus registros ni nombres.",
    "Your name (so the others know who did what)" to "Tu nombre (para que los demás sepan quién hizo qué)",
    "This is an invite to a home, not a device link. Open ☰ › Join a shared home." to "Esto es una invitación a una casa, no un vínculo de dispositivo. Abrí ☰ › Unirme a una casa compartida.",
    "When did I last change the sheets? When do I buy shampoo again?" to "¿Cuándo cambié las sábanas por última vez? ¿Cuándo tengo que volver a comprar shampoo?",
    "Cada remembers for you, and the whole family can share it." to "Cada se acuerda por vos, y toda la familia lo puede compartir.",
    "What do you want to keep track of?" to "¿De qué querés llevar la cuenta?",
    "Things you do every so often (change the sheets) and things you buy again (shampoo). Tap ✓ each time, and Cada tells you when it's due again." to "Lo que hacés cada tanto (cambiar las sábanas) y lo que volvés a comprar (shampoo). Tocá ✓ cada vez y Cada te dice cuándo toca de nuevo.",
    "Pick from ideas" to "Elegir de las ideas",
    "Add my own" to "Agregar algo mío",
    "Add something" to "Agregar algo",
    "Ideas" to "Ideas",
    "Ideas to add" to "Ideas para agregar",
    "Things to do" to "Cosas para hacer",
    "Things to buy again" to "Cosas para volver a comprar",
    "You have all of them already." to "Ya las tenés todas.",
    "Add 1" to "Agregar 1",
    "Add {n}" to "Agregar {n}",
    "Added 1 thing" to "Se agregó 1 cosa",
    "Added {n} things" to "Se agregaron {n} cosas",
    "learned from when you buy it" to "se aprende de cuándo lo comprás",
    "Nothing here with these filters." to "No hay nada con estos filtros.",
    "All" to "Todo",
    "To do" to "Para hacer",
    "To buy" to "Para comprar",
    "Overdue" to "Atrasado",
    "This week" to "Esta semana",
    "No schedule yet" to "Sin frecuencia todavía",
    "Not done yet" to "Todavía no se hizo",
    "Not bought yet" to "Todavía no se compró",
    "today" to "hoy",
    "yesterday" to "ayer",
    "{n} days ago ({date})" to "hace {n} días ({date})",
    "Done {when}" to "Hecho {when}",
    "Bought {when}" to "Comprado {when}",
    "Tap ✓ when you do it" to "Tocá ✓ cuando lo hagas",
    "Tap ✓ when you buy it" to "Tocá ✓ cuando lo compres",
    "tap ✓ when you do it" to "tocá ✓ cuando lo hagas",
    "tap ✓ when you buy it" to "tocá ✓ cuando lo compres",
    "Log it again and Cada learns how often" to "Anotalo otra vez y Cada aprende cada cuánto",
    "1 day late" to "1 día de atraso",
    "{n} days late" to "{n} días de atraso",
    "Due today" to "Toca hoy",
    "Buy today" to "Comprar hoy",
    "Next: tomorrow" to "Próxima vez: mañana",
    "Next: in {n} days ({date})" to "Próxima vez: en {n} días ({date})",
    "Next: {date}" to "Próxima vez: {date}",
    "every day" to "todos los días",
    "every week" to "cada semana",
    "every month" to "cada mes",
    "every year" to "cada año",
    "about every week" to "más o menos cada semana", // built: learnedText
    "about every month" to "más o menos cada mes", // built: learnedText
    "about every year" to "más o menos cada año", // built: learnedText
    "Probably running low ({n} days)" to "Probablemente se está acabando ({n} días)",
    "Probably running low (1 day)" to "Probablemente se está acabando (1 día)",
    "every {n} days" to "cada {n} días",
    "every {n} weeks" to "cada {n} semanas",
    "every {n} months" to "cada {n} meses",
    "every {n} years" to "cada {n} años",
    "Done today: {name}" to "Hecho hoy: {name}",
    "Bought {name} today" to "Compraste {name} hoy",
    "{name}: logged {day}" to "{name}: anotado {day}",
    "Set to {every}" to "Frecuencia: {every}",
    "Set to {every}; you usually do it {learned}" to "Frecuencia: {every}; en general lo hacés {learned}",
    "Learned from your log: {every}" to "Aprendido de lo que anotaste: {every}",
    "Bought on another day…" to "Lo compré otro día…",
    "Done on another day…" to "Lo hice otro día…",
    "1 time" to "1 vez",
    "{n} times" to "{n} veces",
    "changed by {name}" to "cambiado por {name}",
    "Something I do" to "Algo que hago",
    "Something I buy" to "Algo que compro",
    "Shampoo" to "Shampoo",
    "Change the sheets" to "Cambiar las sábanas",
    "How much you buy (optional)" to "Cuánto comprás (opcional)",
    "1 L" to "1 L",
    "How often" to "Cada cuánto",
    "I'm not sure: learn it from when I log it" to "No sé: aprendelo de cuándo lo anoto",
    "Every" to "Cada",
    "days" to "días",
    "weeks" to "semanas",
    "months" to "meses",
    "years" to "años",
    "At most 10 years." to "Como mucho 10 años.",
    "Room or group (optional)" to "Lugar o grupo (opcional)",
    "Clean the bathroom" to "Limpiar el baño",
    "Clean the fridge" to "Limpiar la heladera",
    "Water the plants" to "Regar las plantas",
    "Change the toothbrush" to "Cambiar el cepillo de dientes",
    "Change the water filter" to "Cambiar el filtro de agua",
    "Smoke alarm battery" to "Pila del detector de humo",
    "Toothpaste" to "Pasta de dientes",
    "Toilet paper" to "Papel higiénico",
    "Dish soap" to "Detergente",
    "Laundry detergent" to "Jabón para la ropa",
    "Bedroom" to "Dormitorio",
    "Bathroom" to "Baño",
    "Kitchen" to "Cocina",
    "Turn on" to "Activar",
    "No thanks" to "No, gracias",
    "Each day, what is due" to "Cada día, lo que toca",
    "At" to "A las",
    "Notifications are off for Cada, so this won't ring." to "Las notificaciones de Cada están apagadas, así que esto no va a sonar.",
    "Only on days when something is due. The lock screen shows only \"Cada reminder\"." to "Solo los días en que algo toca. La pantalla bloqueada muestra solo \"Recordatorio de Cada\".",
    "Cada reminder" to "Recordatorio de Cada",
    "Due today: {names}" to "Toca hoy: {names}",
    "{n} things are due: {names}" to "Tocan {n} cosas: {names}",
    "and {n} more" to "y {n} más",
    // Cada cold UX review 2026-11-30 (U-K1..U-K21)
    "Change this time" to "Cambiar esta vez",
    "How much you bought" to "Cuánto compraste",
    "1 time logged" to "1 vez anotada",
    "{n} times logged" to "{n} veces anotadas",
    "Added 1 time from the backup" to "Se agregó 1 vez desde la copia",
    "Added {n} times from the backup" to "Se agregaron {n} veces desde la copia",
    "Added {n} times from the backup ({h} new homes)" to "Se agregaron {n} veces desde la copia ({h} casas nuevas)",
    "Nothing new in that backup: everything in it is already here" to "Nada nuevo en esa copia: todo lo que tiene ya está acá",
    "Another device" to "Otro dispositivo",
    "This device" to "Este dispositivo",
    "{name} (this device)" to "{name} (este dispositivo)",
    "that device" to "ese dispositivo",
    "Your devices" to "Tus dispositivos",
    "Your devices ({n})" to "Tus dispositivos ({n})",
    "These devices have your homes and get every change." to "Estos dispositivos tienen tus casas y reciben cada cambio.",
    "Remove {name}?" to "¿Quitar {name}?",
    "It stops getting new changes. What it already has stays on it until it is reset or Cada is uninstalled there." to "Deja de recibir cambios nuevos. Lo que ya tiene queda ahí hasta que se restablezca o se desinstale Cada en ese dispositivo.",
    "Removed {name}" to "Se quitó {name}",
    "Couldn't remove it. Try again." to "No se pudo quitar. Probá de nuevo.",
    "Bought today" to "Comprado hoy",
    "Done today" to "Hecho hoy",
    "Mark {name} bought today" to "Marcar {name} como comprado hoy",
    "Mark {name} done today" to "Marcar {name} como hecho hoy",
    "Cada can tell you at {time} what is due." to "Cada puede avisarte a las {time} lo que toca.",
    "Change time" to "Cambiar la hora",
    "Cada counts from the last time. Leave Not yet for anything you'll do from now on." to "Cada cuenta desde la última vez. Dejá Todavía no en lo que vas a empezar a hacer desde ahora.",
    "When did you last…?" to "¿Cuándo fue la última vez?",
    "Not yet" to "Todavía no",
    "A week ago" to "Hace una semana",
    "A month ago" to "Hace un mes",
    "Pick a day…" to "Elegir un día…",
    "Last time" to "Última vez",
    "Last bought" to "Última compra",
    "Waiting for a first time" to "Esperando la primera vez",
    "Left empty, Cada learns it from when you log it." to "Si lo dejás vacío, Cada lo aprende de cuándo lo anotás.",
    "Type a name" to "Escribí un nombre",
    "Cada keeps running in the tray, by the clock, so it can sync and remind you. It starts with the computer; Quit is in its tray menu." to "Cada sigue funcionando en la bandeja, junto al reloj, para sincronizar y avisarte. Se abre al prender la computadora; Salir está en su menú de la bandeja.",
    "Couldn't save the file" to "No se pudo guardar el archivo",
    "Saved “{file}” in {folder}" to "Se guardó “{file}” en {folder}",
    "Couldn't save the password. Try again." to "No se pudo guardar la contraseña. Probá de nuevo.",
    "Share {name}?" to "¿Compartir {name}?",
    "Everyone you invite sees and logs the same list on their own phone. Nothing is shared until you send the invite." to "Cada persona que invites ve y anota la misma lista en su propio teléfono. No se comparte nada hasta que mandes la invitación.",
    "Create invite" to "Crear invitación",
    "Deleted homes" to "Casas borradas",
    "Nothing here." to "No hay nada acá.",
    "Put back" to "Recuperar",
    "Deleted {name} for everyone in {home}" to "Se borró {name} para todos en {home}",
    "It is shared: it goes from every device that joined it, with the {times} in it." to "Es compartida: se borra de cada dispositivo que se unió, con las {times} que tiene.",
    "It goes from {people}'s devices too, with the {times} in it." to "Se borra también de los dispositivos de {people}, con las {times} que tiene.",
    "Removed {day} from {name}" to "Se quitó {day} de {name}",
    "Remove {day} from {name}" to "Quitar {day} de {name}",
    "Enter a link code" to "Escribir un código para vincular",
    "Show a link code" to "Mostrar un código para vincular",
    "On your other device, open Cada and tap Enter a link code (on its first screen or in its menu), then type this code or scan it." to "En tu otro dispositivo, abrí Cada y tocá Escribir un código para vincular (en su primera pantalla o en su menú), y escribí este código o escanealo.",
)
