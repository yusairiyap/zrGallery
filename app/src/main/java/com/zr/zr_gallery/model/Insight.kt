package com.zr.zr_gallery.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * What the phone worked out about one photo or video. Everything here was
 * found on the phone and stays in the app's own database.
 */
data class Insight(
    val id: String,
    /** Changes when the file does, so an edited photo is looked at again. */
    val stamp: Long,
    /** Which steps have run, a sum of the constants below. */
    val done: Int = 0,
    /** Lower-case label to how sure the model was, 0..1. */
    val labels: Map<String, Float> = emptyMap(),
    /** Words found in the picture, as they appear. */
    val text: String = "",
    val faces: Int = 0,
    /** The biggest face's share of the picture, 0..1. */
    val faceShare: Float = 0f,
    /** The best smile, 0..1. */
    val smile: Float = 0f,
    val lat: Double = Double.NaN,
    val lon: Double = Double.NaN,
    /** 64-bit look of the picture, for finding similar ones. */
    val hash: Long = 0,
    /** 0 blurred .. 1 crisp. */
    val sharp: Float = 0f,
    val colourful: Float = 0f,
    /** Average brightness, 0..1. */
    val bright: Float = 0f,
    /** A bit per colour in [colourNames] that fills a good part of the picture. */
    val colours: Int = 0,
) {
    val hasPlace: Boolean get() = Geo.valid(lat, lon)

    companion object {
        const val LOOK = 1
        const val LABELS = 2
        const val TEXT = 4
        const val FACES = 8
        const val PLACE = 16
    }
}

val colourNames = listOf("red", "orange", "yellow", "green", "blue", "purple", "pink", "brown", "black", "white", "grey")

/** Numbers taken straight from the pixels of a small copy of the picture. */
object Look {
    class Result(val hash: Long, val sharp: Float, val colourful: Float, val bright: Float, val colours: Int)

    private fun luma(c: Int) = (((c shr 16) and 255) * 54 + ((c shr 8) and 255) * 183 + (c and 255) * 19) shr 8

    fun of(px: IntArray, w: Int, h: Int): Result {
        val lum = IntArray(px.size) { luma(px[it]) }
        // Hash: is each of 9 x 8 areas brighter than the one to its right?
        var hash = 0L
        val cells = IntArray(72)
        for (y in 0 until 8) for (x in 0 until 9) {
            val x0 = x * w / 9; val x1 = max(x0 + 1, (x + 1) * w / 9)
            val y0 = y * h / 8; val y1 = max(y0 + 1, (y + 1) * h / 8)
            var s = 0L; var n = 0
            for (yy in y0 until min(h, y1)) for (xx in x0 until min(w, x1)) { s += lum[yy * w + xx]; n++ }
            cells[y * 9 + x] = if (n == 0) 0 else (s / n).toInt()
        }
        for (y in 0 until 8) for (x in 0 until 8) hash = (hash shl 1) or (if (cells[y * 9 + x] > cells[y * 9 + x + 1]) 1L else 0L)

        // Sharpness: how much edges vary, taken from the crispest of 16 parts,
        // so a soft background behind a sharp subject still counts as sharp.
        var crisp = 0.0
        for (by in 0 until 4) for (bx in 0 until 4) {
            var s = 0.0; var s2 = 0.0; var n = 0
            for (y in max(1, by * h / 4) until min(h - 1, (by + 1) * h / 4)) for (x in max(1, bx * w / 4) until min(w - 1, (bx + 1) * w / 4)) {
                val i = y * w + x
                val v = (4 * lum[i] - lum[i - 1] - lum[i + 1] - lum[i - w] - lum[i + w]).toDouble()
                s += v; s2 += v * v; n++
            }
            if (n > 0) crisp = max(crisp, s2 / n - (s / n) * (s / n))
        }

        val tally = IntArray(colourNames.size)
        var rg = 0.0; var rg2 = 0.0; var yb = 0.0; var yb2 = 0.0; var sum = 0L
        for (i in px.indices) {
            val c = px[i]
            val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            val a = (r - g).toDouble(); val d = (r + g) / 2.0 - b
            rg += a; rg2 += a * a; yb += d; yb2 += d * d
            sum += lum[i]
            tally[colourOf(r, g, b)]++
        }
        val n = px.size.toDouble()
        val sd = sqrt(max(0.0, rg2 / n - (rg / n) * (rg / n)) + max(0.0, yb2 / n - (yb / n) * (yb / n)))
        val mean = sqrt((rg / n) * (rg / n) + (yb / n) * (yb / n))
        var bits = 0
        for (k in tally.indices) {
            // Plain dark, pale and brown areas are everywhere, so they need to fill more.
            val need = if (k >= 7) 0.4 else 0.14
            if (tally[k] > n * need) bits = bits or (1 shl k)
        }
        return Result(
            hash, (sqrt(crisp) / 45).toFloat().coerceIn(0f, 1f), ((sd + 0.3 * mean) / 100).toFloat().coerceIn(0f, 1f),
            (sum / n / 255).toFloat(), bits,
        )
    }

    /** Index into [colourNames]. */
    fun colourOf(r: Int, g: Int, b: Int): Int {
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val sat = if (mx == 0) 0f else (mx - mn).toFloat() / mx
        if (mx < 45) return 8
        if (sat < 0.18f) return if (mx > 205) 9 else if (mx < 70) 8 else 10
        val d = (mx - mn).toFloat()
        val hue = when (mx) {
            r -> 60 * (((g - b) / d + 6) % 6)
            g -> 60 * ((b - r) / d + 2)
            else -> 60 * ((r - g) / d + 4)
        }
        return when {
            hue < 14 || hue >= 345 -> if (sat < 0.5f && mx > 170) 6 else 0
            hue < 42 -> if (mx < 160 || sat < 0.45f) 7 else 1
            hue < 68 -> 2
            hue < 170 -> 3
            hue < 255 -> 4
            hue < 290 -> 5
            else -> 6
        }
    }

    fun distance(a: Long, b: Long) = java.lang.Long.bitCount(a xor b)
    /** Flat pictures (a black frame, a blank page) all look alike, so they never count as similar. */
    fun telling(hash: Long) = java.lang.Long.bitCount(hash) in 6..58
}

/** Kinds of paper and screens, worked out from the words in the picture. */
object Documents {
    private val receipt = listOf("total", "subtotal", "cash", "change", "tax", "gst", "sst", "vat", "invoice", "receipt", "qty", "amount", "jumlah", "resit", "baki", "tunai", "payment", "order no", "bill")
    private val identity = listOf("passport", "identity card", "driving licence", "driving license", "driver license", "driver's license", "kad pengenalan", "mykad", "warganegara", "nationality", "date of birth", "lesen memandu", "surname", "given names", "id card", "student id", "valid thru", "expiry date")
    private val money = Regex("""(?:rm|\$|€|£|¥|usd|myr|sgd|idr|rp)?\s?\d{1,6}[.,]\d{2}\b""")

    private fun hits(t: String, words: List<String>) = words.count { Regex("(?<![a-z])" + Regex.escape(it) + "(?![a-z])").containsMatchIn(t) }

    /** receipts, ids, documents or null. [screenshot] pictures full of words are not paper. */
    fun kind(text: String, labels: Map<String, Float>, screenshot: Boolean): String? {
        if ((labels["passport"] ?: 0f) >= 0.7f) return "ids"
        val t = text.lowercase()
        val letters = t.count { it.isLetterOrDigit() }
        if (letters < 20) return null
        if (hits(t, identity) >= 2 || t.contains("p<") && t.contains("<<")) return "ids"
        val prices = money.findAll(t).take(6).count()
        if (!screenshot && (hits(t, receipt) >= 2 && prices >= 2 || labels.containsKey("receipt") && prices >= 1)) return "receipts"
        if (screenshot) return null
        val words = Regex("""[\p{L}]{2,}""").findAll(t).count()
        val paper = listOf("paper", "receipt", "whiteboard", "blackboard", "newspaper", "news", "menu", "presentation").any { (labels[it] ?: 0f) > 0.55f }
        return if (words >= 60 || paper && words >= 12) "documents" else null
    }
}

/** One smart category: which labels put a picture in it, and what people call it. */
class Category(val id: String, val name: String, val labels: Set<String>, val also: Set<String> = emptySet(), val sure: Float = 0.6f)

private fun set(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** Everything pictures are sorted into, in the order the Smart tab shows it. */
val categories: List<Category> = listOf(
    Category("people", "People", emptySet(), set("person,people,face,portrait,man,woman,human,friend")),
    Category("selfies", "Selfies", set("selfie"), set("selfie")),
    Category("groups", "Group photos", set("crowd,team,community"), set("group,group photo,crowd,family,friends,team"), 0.7f),
    Category("kids", "Babies and kids", set("baby,child"), set("baby,kid,kids,child,children,toddler"), 0.65f),
    Category("pets", "Pets", set("dog,cat,pet,cat-like,shetland sheepdog,shikoku,basset hound,boxer,cairn terrier,dalmatian,gerbil,pixie-bob,ragdoll,sphynx"), set("pet,dog,cat,puppy,kitten")),
    Category("animals", "Animals", set("bird,horse,cattle,bear,butterfly,insect,duck,turtle,crocodile,penguin,bull,pomacentridae,aquarium,herd,animal,fish,bullfighting,dinosaur,larva,monkey,pest,primate,rodeo,safari,seal,waterfowl,zoo,shell,reef"), set("animal,wildlife,bird,fish,zoo")),
    Category("food", "Food and drinks", set("food,fast food,cheeseburger,pizza,bento,cake,cuisine,vegetable,fruit,coffee,juice,wine,bread,lunch,supper,cookie,couscous,pho,sushi,pasteles,gelato,hot dog,alcohol,cola,cappuccino,sushi,tableware,cutlery,pie,icing,cheese,candy,eating,meal,menu,picnic,cookware and bakeware"), set("food,meal,eat,dinner,lunch,breakfast,drink,restaurant,cooking,coffee,dessert,makan"), 0.65f),
    Category("vehicles", "Cars and vehicles", set("car,vehicle,motorcycle,bicycle,van,bumper,tire,wheel,racing,truck,bus,tractor,windshield,license plate,vehicle door,rickshaw,odometer,race"), set("car,vehicle,motorcycle,motorbike,bike,bicycle,truck,lorry,bus,kereta,ride"), 0.65f),
    Category("transport", "Planes, trains and boats", set("aircraft,airplane,airliner,boat,sailboat,ship,train,cockpit,rafting,helicopter,aviation,aerospace engineering,brig,canoe,clipper,frigate,kayak,rocket,rowing,skiff,speedboat,submarine"), set("plane,airplane,aeroplane,flight,airport,train,boat,ship,ferry,sail"), 0.65f),
    Category("buildings", "Buildings", set("building,skyscraper,tower,church,castle,factory,bridge,infrastructure,mosque,temple,monument,ruins,cathedral,lighthouse,tower block,condominium,house,mansion,skyline,facade,palace,barn,brick,dam,roof,construction"), set("building,architecture,skyscraper,tower,house,city,bridge,landmark,castle,mosque,church,temple,skyline"), 0.65f),
    Category("rooms", "Rooms and home", set("room,couch,desk,shelf,chair,bathroom,kitchen,interior,curtain,cabinetry,sink,bathing,cushion,bedroom,television,lampshade,stairs,armrest,bunk bed,countertop,drawer,laundry,loveseat,pillow"), set("room,furniture,interior,kitchen,bedroom,bathroom,living room,sofa,home"), 0.7f),
    Category("beach", "Beach and water", set("beach,sea,ocean,lake,river,waterfall,surfing,swimming,surfboard,pool,scuba diving,cliff,wetsuit,coast,pier,swimming pool,reef,sand,snorkeling,underwater,wakeboarding,waterskiing,windsurfing,tubing,dam"), set("beach,sea,ocean,island,lake,river,waterfall,pool,water,pantai"), 0.65f),
    Category("mountains", "Mountains and outdoors", set("mountain,rock,rock climbing,himalayan,iceberg,glacier,canyon,desert,prairie,forest,jungle,cave,volcano,field,hiking,camping,bonfire,backpacking,caving,dune,ranch,swamp,farm"), set("mountain,hill,hiking,forest,jungle,outdoor,camping,nature,landscape"), 0.65f),
    Category("sky", "Sky and sunsets", set("sky,sunset,cloud,moon,star,rainbow,aurora,horizon,dusk,sunrise,lightning,comet,fog,nebula,storm,space"), set("sky,sunset,sunrise,cloud,moon,star,rainbow"), 0.75f),
    Category("plants", "Flowers and plants", set("flower,petal,plant,garden,tree,leaf,flora,twig,branch,houseplant,flowerpot,bouquet,rose,moss,park"), set("flower,plant,garden,tree,leaf,rose,bunga"), 0.75f),
    Category("snow", "Snow", set("snowboarding,skiing,sled,snow,ice skating,snowman,curling,icicle,ice,sledding"), set("snow,ski,winter,ice")),
    Category("events", "Parties and shows", set("event,concert,fireworks,wedding,bride,party,graduation,circus,musical instrument,stage,nightclub,christmas,santa claus,balloon,prom,veil,ferris wheel,parade,festival,carnival,ballroom,dance,deejay,diwali,groom,hanukkah,marriage,singer,sparkler,thanksgiving,musician"), set("party,concert,wedding,fireworks,birthday,graduation,festival,celebration,event,music,show"), 0.65f),
    Category("sports", "Sports", set("sports,stadium,soccer,football,basketball,ball,rugby,running,skateboard,gymnastics,cycling,badminton,tennis,cricket,ballgame,marathon,wrestling,boxing,skating,roller,juggling,archery,skateboarder,softball,longboard,polo,competition,unicycle"), set("sport,football,soccer,basketball,badminton,gym,match,game,running"), 0.65f),
    Category("fashion", "Clothes and style", set("dress,shoe,jacket,jeans,jersey,sari,gown,handbag,sunglasses,necktie,tuxedo,footwear,hat,fashion,sneakers,outerwear,suit,swimwear,lipstick,jewellery,watch,scarf,bangle,beanie,blazer,bracelet,cap,denim,leggings,necklace,shorts,tie,tights,leather"), set("clothes,dress,shoe,outfit,fashion,watch,bag,style"), 0.75f),
    Category("art", "Art and drawings", set("comics,statue,poster,drawing,painting,cartoon,sculpture,art,graffiti,mural,sketch,illustration,museum,watercolor paint,tattoo,crochet,needlework,quilting,knitting,miniature,porcelain"), set("art,drawing,painting,poster,comic,cartoon,statue"), 0.65f),
    Category("tech", "Gadgets", set("computer,laptop,mobile phone,gadget,keyboard,camera,electronics,television,joystick,headphones,robot,monitor,subwoofer"), set("computer,laptop,phone,gadget,keyboard,camera,tech"), 0.65f),
    Category("night", "Night", set("nightclub,neon,night,fireworks,moon,sparkler,nebula"), set("night,dark,neon"), 0.65f),
    Category("documents", "Documents", emptySet(), set("document,paper,letter,form,notes,page,dokumen")),
    Category("receipts", "Receipts and bills", emptySet(), set("receipt,bill,invoice,resit,bil")),
    Category("ids", "IDs and cards", emptySet(), set("id,passport,licence,license,identity card,ic,card")),
    Category("text", "Pictures with text", emptySet(), set("text,words,writing,quote")),
)

fun categoryById(id: String) = categories.firstOrNull { it.id == id }

/** The categories one picture belongs to. */
fun categoriesOf(i: Insight, screenshot: Boolean): Set<String> {
    val out = LinkedHashSet<String>()
    for (c in categories) if (c.labels.any { (i.labels[it] ?: 0f) >= c.sure }) out += c.id
    if (i.faces > 0) out += "people"
    if (i.faces >= 3) out += "groups"
    // One big face, or two leaning in, is most likely a selfie; the model's own guess counts too.
    if (i.faces in 1..2 && i.faceShare > 0.09f && (i.labels["selfie"] ?: 0f) >= 0.5f) out += "selfies"
    if (screenshot) out -= setOf("selfies", "people", "groups")
    // Dark pictures count as night only when there is something to see.
    if (i.done and Insight.LOOK != 0 && i.bright in 0.04f..0.2f && i.sharp > 0.25f && !screenshot) out += "night"
    val paper = Documents.kind(i.text, i.labels, screenshot)
    if (paper != null) { out += paper; if (paper != "documents") out += "documents" }
    if (i.text.count { it.isLetterOrDigit() } >= 25) out += "text"
    return out
}

/**
 * How well a picture would do in a collage, video or frame, 0..1. Rewards
 * crisp, colourful, well-lit pictures of people and scenery, and leaves
 * out paperwork and screenshots.
 */
fun creativeScore(i: Insight, cats: Set<String>, screenshot: Boolean, shortSide: Int): Float {
    if (screenshot || i.done and Insight.LOOK == 0) return 0f
    if (cats.any { it == "documents" || it == "receipts" || it == "ids" }) return 0f
    if (shortSide in 1..699) return 0f
    var s = 0.34f * min(1f, i.sharp * 1.6f) + 0.24f * min(1f, i.colourful * 1.8f)
    s += 0.14f * (1f - min(1f, abs(i.bright - 0.48f) / 0.4f))
    val scenic = setOf("beach", "mountains", "sky", "plants", "buildings", "events", "pets", "animals", "food")
    s += min(0.16f, cats.count { it in scenic } * 0.08f)
    if (i.faces > 0) s += 0.05f + 0.1f * i.smile
    if (i.sharp < 0.2f) s *= 0.5f
    if ("text" in cats) s *= 0.75f
    return s.coerceIn(0f, 1f)
}

const val CREATIVE_BAR = 0.66f

/** A picture's facts for finding look-alikes. */
class Shot(val id: String, val timeMs: Long, val hash: Long, val sharp: Float, val pixels: Long, val size: Long)

/**
 * Groups of pictures that look the same: copies anywhere in the library,
 * and near-identical shots taken within [windowMs]. The best one of each
 * group (crispest, then biggest) comes first.
 */
fun similarGroups(shots: List<Shot>, windowMs: Long = 5 * 60_000L, maxDistance: Int = 7): List<List<Shot>> {
    val list = shots.filter { Look.telling(it.hash) }.sortedBy { it.timeMs }
    val parent = IntArray(list.size) { it }
    fun root(i: Int): Int { var r = i; while (parent[r] != r) { parent[r] = parent[parent[r]]; r = parent[r] }; return r }
    val byHash = HashMap<Long, Int>()
    for (i in list.indices) {
        byHash.put(list[i].hash, i)?.let { parent[root(i)] = root(it) }
        var j = i - 1
        while (j >= 0 && i - j <= 60 && list[i].timeMs - list[j].timeMs <= windowMs) {
            if (Look.distance(list[i].hash, list[j].hash) <= maxDistance) parent[root(i)] = root(j)
            j--
        }
    }
    return list.indices.groupBy { root(it) }.values.filter { it.size > 1 }
        .map { g -> g.map { list[it] }.sortedWith(compareByDescending<Shot> { (it.sharp * 20).toInt() }.thenByDescending { it.pixels }.thenByDescending { it.size }) }
        .sortedByDescending { g -> g.drop(1).sumOf { it.size } }
}

/** How alike two pictures are, 0..1, from what is in them, their colours and their look. */
fun likeness(a: Insight, b: Insight): Float {
    var both = 0f; var any = 0f
    for (k in a.labels.keys + b.labels.keys) {
        val x = a.labels[k] ?: 0f; val y = b.labels[k] ?: 0f
        both += min(x, y); any += max(x, y)
    }
    val what = if (any > 0f) both / any else 0f
    val union = Integer.bitCount(a.colours or b.colours)
    val colour = if (union == 0) 0f else Integer.bitCount(a.colours and b.colours).toFloat() / union
    val look = if (Look.telling(a.hash) && Look.telling(b.hash)) max(0f, 1f - Look.distance(a.hash, b.hash) / 26f) else 0f
    val people = if ((a.faces > 0) == (b.faces > 0)) 0.1f else 0f
    return 0.5f * what + 0.17f * colour + 0.23f * look + people
}
