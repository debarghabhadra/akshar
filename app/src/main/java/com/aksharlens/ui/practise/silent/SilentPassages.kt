package com.aksharlens.ui.practise.silent

/**
 * A Silent Reading passage: a short title and two or three pages (one paragraph each) of four
 * short lines (Class 1 to 3). Each line is one row on the card, kept to 3–4 words, so the text can
 * be very big and a look back of one word is a jump the front camera can see. [paragraphs] are the
 * pages; [lines] is every line in order: the eye tracker and the parent summary count these.
 */
/** Rows on the reading card: every page fits in these, in the same place as calibration. */
const val SILENT_ROWS = 4

data class SilentPassage(val title: String, val paragraphs: List<List<String>>) {
    val lines: List<String> get() = paragraphs.flatten()

    /** Index in [lines] of the first line of each paragraph. */
    val paragraphStarts: List<Int>
        get() = paragraphs.runningFold(0) { acc, p -> acc + p.size }.dropLast(1)
}

/** Hindi passages (12, shown in a random order, see [PassageRotation]). Each page is one paragraph. */
val HINDI_PASSAGES = listOf(
    SilentPassage(
        "स्कूल",
        listOf(
            listOf("सुबह का समय था।", "बच्चे साथ मिलकर", "स्कूल जा रहे थे।", "धूप खिली हुई थी।"),
            listOf("अध्यापक कक्षा में आए।", "उन्होंने किताब खोली।", "सबने पढ़ना शुरू किया।", "कक्षा में शांति थी।"),
            listOf("फिर घंटी बजी।", "खेलने का समय हुआ।", "बच्चे बाहर दौड़े।", "आज बहुत मज़ा आया।"),
        ),
    ),
    SilentPassage(
        "पतंग",
        listOf(
            listOf("आशा के पास पतंग है।", "पतंग का रंग लाल है।", "उसकी पूँछ लंबी है।", "आशा छत पर गई।"),
            listOf("हवा तेज़ चल रही है।", "पतंग ऊपर उड़ गई।", "वह बहुत ऊँची गई।", "आशा ने डोर पकड़ी।"),
            listOf("एक चिड़िया पास आई।", "पतंग आसमान में नाची।", "आशा हँसने लगी।", "कितना अच्छा दिन था!"),
        ),
    ),
    SilentPassage(
        "बारिश",
        listOf(
            listOf("आसमान में बादल आए।", "आसमान काला हो गया।", "फिर बारिश होने लगी।", "टप टप टप टप।"),
            listOf("तालाब में मेंढक बोले।", "पेड़ हरे हो गए।", "हमने बरसाती पहनी।", "हम पानी में कूदे।"),
            listOf("हमने कागज़ की नाव बनाई।", "नाव पानी में चली।", "फिर बारिश रुक गई।", "हमने इंद्रधनुष देखा।"),
        ),
    ),
    SilentPassage(
        "आम",
        listOf(
            listOf("हम बाज़ार गए।", "वहाँ बहुत भीड़ थी।", "पापा ने आम खरीदे।", "आम की खुशबू मीठी थी।"),
            listOf("घर आकर माँ ने", "आम धोए और काटे।", "हम ज़मीन पर बैठे।", "हमने साथ में खाए।"),
            listOf("रस मेरे हाथों पर", "बहने लगा।", "आम मुझे बहुत पसंद है।", "मुझे एक और चाहिए!"),
        ),
    ),
    SilentPassage(
        "बिल्ली",
        listOf(
            listOf("मेरी बिल्ली का नाम", "मिनी है।", "उसके बाल नरम हैं।", "वह दूध पीती है।"),
            listOf("सुबह वह धूप में", "सो जाती है।", "रात को वह गेंद से", "खेलती है।"),
            listOf("जब मैं घर आता हूँ,", "मिनी दौड़कर आती है।", "वह गोद में बैठती है।", "मुझे मिनी प्यारी है।"),
        ),
    ),
    SilentPassage(
        "बगीचा",
        listOf(
            listOf("घर के पीछे", "एक छोटा बगीचा है।", "उसमें लाल फूल खिले हैं।", "एक आम का पेड़ है।"),
            listOf("एक तितली आई।", "वह फूल पर बैठी।", "एक मधुमक्खी भी आई।", "वह गुनगुना रही थी।"),
            listOf("हर शाम हम", "पौधों को पानी देते हैं।", "बगीचा हर दिन", "थोड़ा बढ़ता है।"),
        ),
    ),
    SilentPassage(
        "मेला",
        listOf(
            listOf("गाँव में मेला लगा।", "हम दादी के साथ गए।", "वहाँ रंगीन बत्तियाँ थीं।", "गाने बज रहे थे।"),
            listOf("हमने झूला झूला।", "झूला ऊपर नीचे गया।", "रवि ने गुब्बारा लिया।", "गुब्बारा नीला था।"),
            listOf("सबने मिठाई खाई।", "दादी ने ढोल दिलाया।", "हम धीरे धीरे घर लौटे।", "वह रात बहुत सुंदर थी।"),
        ),
    ),
    SilentPassage(
        "चिड़िया",
        listOf(
            listOf("पेड़ पर एक चिड़िया है।", "वह छोटी और भूरी है।", "उसने चारों ओर देखा।", "फिर वह उड़ गई।"),
            listOf("वह तिनके लेकर आई।", "वह घास भी लाई।", "उसने एक गोल घोंसला", "पेड़ पर बनाया।"),
            listOf("एक दिन हमने सुना,", "चीं चीं चीं!", "अब उसके दो बच्चे हैं।", "वह उन्हें दाना खिलाती है।"),
        ),
    ),
    SilentPassage(
        "खेल",
        listOf(
            listOf("स्कूल के बाद", "हम मैदान गए।", "हम लाल गेंद ले गए।", "हमारे दोस्त भी आए।"),
            listOf("हमने गेंद से खेला।", "रवि ने गेंद ऊपर फेंकी।", "मीना ने गेंद पकड़ी।", "सब ताली बजाने लगे।"),
            listOf("फिर हम घास पर बैठे।", "हमने ठंडा पानी पिया।", "हम हँसे और बातें कीं।", "फिर हम घर गए।"),
        ),
    ),
    SilentPassage(
        "रेलगाड़ी",
        listOf(
            listOf("हम स्टेशन गए।", "रेलगाड़ी लंबी थी।", "हम रेलगाड़ी में बैठे।", "मैं खिड़की के पास बैठा।"),
            listOf("वह छुक-छुक चली।", "हमें हरे खेत दिखे।", "गाय और बकरी दिखीं।", "एक बड़ी नदी दिखी।"),
            listOf("हमने खाना खाया।", "रेलगाड़ी चलती रही।", "आख़िर में हम", "नानी के घर पहुँचे।"),
        ),
    ),
    SilentPassage(
        "चाँद",
        listOf(
            listOf("दिन खत्म हो गया।", "रात को चाँद निकला।", "चाँद गोल और सफ़ेद था।", "आसमान में तारे थे।"),
            listOf("हम छत पर बैठे।", "दादी हमारे साथ थीं।", "उन्होंने एक कहानी सुनाई,", "एक चालाक लोमड़ी की।"),
            listOf("ठंडी हवा चल रही थी।", "मेरी आँखें भारी हुईं।", "मैंने शुभ रात्रि कहा।", "फिर हम सो गए।"),
        ),
    ),
    SilentPassage(
        "नदी",
        listOf(
            listOf("गाँव के पास नदी है।", "उसका पानी ठंडा है।", "पानी साफ़ है।", "वह धूप में चमकता है।"),
            listOf("मछलियाँ तैर रही थीं।", "बत्तखें पानी पर थीं।", "एक नाव धीरे से गई।", "नाविक ने हाथ हिलाया।"),
            listOf("हमने किनारे पर खेला।", "हमने रेत के ढेर बनाए।", "हमने पानी में पैर डाले।", "बहुत मज़ा आया।"),
        ),
    ),
)

/** English passages (12, shown in a random order). Each page is one paragraph. */
val ENGLISH_PASSAGES = listOf(
    SilentPassage(
        "School",
        listOf(
            listOf("It was early morning.", "The children walked", "to school together.", "The sun was bright."),
            listOf("The teacher came in.", "She opened a book.", "Everyone began to read.", "The class was quiet."),
            listOf("Then the bell rang.", "It was time to play.", "The children ran outside.", "School was fun today."),
        ),
    ),
    SilentPassage(
        "The kite",
        listOf(
            listOf("Asha has a kite.", "Her kite is red.", "It has a long tail.", "She takes it outside."),
            listOf("The wind is strong.", "Up goes the kite!", "It flies very high.", "Asha holds the string."),
            listOf("A bird flies by.", "The kite dances high.", "Asha runs and smiles.", "What a happy day!"),
        ),
    ),
    SilentPassage(
        "Rain",
        listOf(
            listOf("Dark clouds came.", "The sky turned grey.", "Then it began to rain.", "Drip, drop, drip, drop."),
            listOf("Frogs sang in the pond.", "The trees looked green.", "We wore our raincoats.", "We jumped in puddles."),
            listOf("We made paper boats.", "They sailed in the water.", "Soon the rain stopped.", "We saw a rainbow."),
        ),
    ),
    SilentPassage(
        "Mangoes",
        listOf(
            listOf("We went to the market.", "It was very busy.", "Papa bought ripe mangoes.", "They smelled so sweet."),
            listOf("At home, Ma washed them.", "She cut them into pieces.", "We sat on the floor.", "We ate them together."),
            listOf("The juice ran down", "my chin and hands.", "Mangoes are my favourite.", "I want one more!"),
        ),
    ),
    SilentPassage(
        "My cat",
        listOf(
            listOf("My cat is called Mini.", "She has soft fur.", "Her eyes are green.", "She likes warm milk."),
            listOf("In the morning,", "she naps in the sun.", "At night she plays", "with a little ball."),
            listOf("When I come home,", "Mini runs to me.", "She sits on my lap.", "I love my cat."),
        ),
    ),
    SilentPassage(
        "The garden",
        listOf(
            listOf("We have a small garden.", "It is behind our house.", "Red flowers grow there.", "There is a mango tree."),
            listOf("A butterfly came by.", "It sat on a flower.", "A bee was busy too.", "It hummed a song."),
            listOf("Every evening, we", "water all the plants.", "The garden grows", "a little more each day."),
        ),
    ),
    SilentPassage(
        "The fair",
        listOf(
            listOf("A fair came to town.", "We went with Dadi.", "There were bright lights", "and happy music."),
            listOf("We rode on the swings.", "They went up and down.", "Ravi got a balloon.", "It was big and blue."),
            listOf("We all ate sweets.", "Dadi bought a toy drum.", "We walked home slowly.", "It was a lovely night."),
        ),
    ),
    SilentPassage(
        "The bird",
        listOf(
            listOf("A bird sat up high.", "She was small and brown.", "She looked all around.", "Then she flew away."),
            listOf("She came back with twigs.", "She brought some grass.", "She made a round nest", "high up in the tree."),
            listOf("One day we heard", "a tiny cheep, cheep!", "Now she has two babies.", "She feeds them every day."),
        ),
    ),
    SilentPassage(
        "Play time",
        listOf(
            listOf("After school, we", "went to the park.", "We took a red ball.", "Our friends came too."),
            listOf("We played with the ball.", "Ravi threw it high.", "Meena caught the ball.", "Everyone clapped."),
            listOf("Then we sat down.", "We drank cool water.", "We laughed and talked.", "Then we went home."),
        ),
    ),
    SilentPassage(
        "The train",
        listOf(
            listOf("We went to the station.", "The train was long.", "We got on the train.", "I sat by the window."),
            listOf("It went chug, chug, chug.", "We saw green fields.", "We saw cows and goats.", "We saw a big river."),
            listOf("We ate our lunch.", "The train went on.", "At last we reached", "Nani's home."),
        ),
    ),
    SilentPassage(
        "The moon",
        listOf(
            listOf("The day was over.", "The moon came out.", "It was round and white.", "Stars filled the sky."),
            listOf("We sat on the roof.", "Dadi was with us.", "She told us a story", "about a clever fox."),
            listOf("The wind was cool.", "My eyes felt heavy.", "I said good night.", "Then we fell asleep."),
        ),
    ),
    SilentPassage(
        "The river",
        listOf(
            listOf("Our village has a river.", "Its water is cool.", "It is clear and clean.", "It shines in the sun."),
            listOf("Fish swim in the river.", "Ducks float on top.", "A boat goes slowly by.", "The boatman waves."),
            listOf("We played on the bank.", "We made little sand hills.", "We splashed our feet.", "It was a fun day."),
        ),
    ),
)

/**
 * Picks the next passage at random, so the child never has to choose. The passages shown most
 * recently (up to half the list) are skipped, so the same one doesn't come back soon.
 * [recent] is newest last. Pure Kotlin, for tests.
 */
object PassageRotation {
    fun next(count: Int, recent: List<Int>, random: kotlin.random.Random = kotlin.random.Random.Default): Int {
        require(count > 0)
        val avoid = recent.takeLast(count / 2).toSet()
        val pool = (0 until count).filter { it !in avoid }.ifEmpty { (0 until count).toList() }
        return pool[random.nextInt(pool.size)]
    }

    /** The recent list after showing [shown], kept to half the list. */
    fun remember(recent: List<Int>, shown: Int, count: Int): List<Int> =
        (recent.filter { it != shown } + shown).takeLast((count / 2).coerceAtLeast(1))

    fun encode(recent: List<Int>): String = recent.joinToString(",")
    fun decode(text: String?): List<Int> = text.orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
}
