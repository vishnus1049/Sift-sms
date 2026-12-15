package app.sift.sms.classify

/** Spending categories worked out from the payee name and SMS text. Pure Kotlin, unit-tested. */
object Categories {
    const val FOOD = "Food & dining"
    const val GROCERY = "Groceries"
    const val FUEL = "Fuel"
    const val SHOPPING = "Shopping"
    const val BILLS = "Bills & recharge"
    const val TRAVEL = "Travel & transport"
    const val ENTERTAINMENT = "Entertainment"
    const val HEALTH = "Health"
    const val EMI = "EMI & loans"
    const val SUBS = "Subscriptions"
    const val CASH = "Cash withdrawal"
    const val CARD = "Card bill payment"
    const val INVEST = "Investments"
    const val TRANSFER = "Transfers"
    const val INCOME = "Income"
    const val OTHER = "Other"

    val ALL = listOf(FOOD, GROCERY, FUEL, SHOPPING, BILLS, TRAVEL, ENTERTAINMENT, SUBS, HEALTH, EMI, INVEST, CASH, CARD, TRANSFER, OTHER)

    private fun rx(vararg words: String) = Regex("""\b(?:${words.joinToString("|")})""", RegexOption.IGNORE_CASE)

    private val RULES = listOf(
        CARD to rx("credit\\s*card\\s*(?:bill|payment|dues)", "card\\s*payment", "cred\\b", "billdesk.*card", "payment.*credit\\s*card"),
        SUBS to rx("spotify", "netflix", "youtube\\s*(?:premium|music)", "prime\\s*(?:video|membership)", "amazon\\s*prime", "hotstar", "jiocinema", "sonyliv", "zee5",
            "apple\\.com", "apple\\s*(?:music|one|icloud)", "icloud", "itunes", "google\\s*(?:one|play)", "audible", "adobe", "microsoft\\s*365", "openai", "chatgpt",
            "linkedin\\s*premium", "wynk", "gaana", "jiosaavn", "subscription", "membership"),
        EMI to rx("emi\\b", "loan", "bajaj\\s*fin", "home\\s*credit", "nach", "ecs\\b", "kotak\\s*prime", "muthoot", "manappuram", "kseb?f", "chitty", "chit\\s*fund"),
        INVEST to rx("mutual\\s*fund", "\\bsip\\b", "zerodha", "groww", "upstox", "angel\\s*one", "kuvera", "coin\\b", "nps\\b", "ppf\\b", "lic\\b", "insurance", "policy\\s*bazaar"),
        FOOD to rx("swiggy(?!\\s*instamart)", "zomato", "restaurant", "cafe", "café", "bakery", "bakers", "eatsure", "domino", "mcdonald", "kfc", "pizza", "burger", "starbucks", "chai", "biryani", "food", "kitchen", "dhaba", "juice", "ice\\s*cream", "hotel\\s+\\w+", "tea\\s*stall", "canteen", "mess\\b"),
        GROCERY to rx("blinkit", "zepto", "big\\s*basket", "bbnow", "instamart", "dmart", "d-mart", "avenue\\s*supermart", "supermarket", "super\\s*market", "hypermarket", "reliance\\s*(?:fresh|smart|retail)", "more\\s*retail", "grocer", "lulu", "margin\\s*free", "supplyco", "vegetable", "fruits", "milma", "jiomart", "provision", "kirana"),
        FUEL to rx("petrol", "fuel", "iocl", "indian\\s*oil", "bpcl", "bharat\\s*petroleum", "hpcl", "hindustan\\s*petroleum", "nayara", "shell\\b", "filling\\s*station", "service\\s*station", "diesel", "cng\\b"),
        BILLS to rx("airtel", "jio", "vodafone", "\\bvi\\b", "bsnl", "kseb", "electricity", "power\\s*bill", "broadband", "act\\s*fibernet", "asianet", "kerala\\s*vision", "tata\\s*play", "dish\\s*tv", "\\bdth\\b", "recharge", "water\\s*authority", "kwa\\b", "indane", "bharat\\s*gas", "hp\\s*gas", "lpg", "gas\\s*bill", "municipal", "property\\s*tax", "bill\\s*pay", "bbps", "postpaid", "wifi"),
        TRAVEL to rx("irctc", "uber", "\\bola\\b", "rapido", "redbus", "makemytrip", "goibibo", "cleartrip", "yatra", "ixigo", "indigo", "air\\s*india", "akasa", "spicejet", "vistara", "ksrtc", "metro", "fastag", "toll", "parking", "railway", "airport", "travels", "cab\\b", "taxi"),
        ENTERTAINMENT to rx("bookmyshow", "pvr", "inox", "cinema", "theatre", "youtube", "google\\s*play", "apple\\.com", "itunes", "steam", "playstation", "sonyliv", "zee5", "gaana", "wynk"),
        HEALTH to rx("pharma", "medical", "medicals", "hospital", "clinic", "apollo", "medplus", "1mg", "tata\\s*1mg", "pharmeasy", "netmeds", "diagnostic", "\\blab\\b", "labs\\b", "dental", "health", "aster", "kims", "ayurved"),
        SHOPPING to rx("amazon", "amzn", "flipkart", "myntra", "ajio", "meesho", "nykaa", "croma", "reliance\\s*digital", "decathlon", "ikea", "tata\\s*cliq", "trends", "lifestyle", "pantaloons", "max\\s*fashion", "zudio", "westside", "bata", "textiles", "silks", "jewell", "electronics", "mobiles", "store", "mall\\b", "shop", "retail"),
    )

    /** A name like "RAHUL K" or "Anu Mathew": probably a person, i.e. a transfer. */
    private val PERSON = Regex("""^[A-Za-z]+(?:\s+[A-Za-z.]+){0,3}$""")
    private val BUSINESS_WORDS = rx("pvt", "private", "ltd", "limite", "limited", "retail", "llc", "inc\\b", "llp", "enterprises", "traders", "store", "services", "solutions", "technologies", "india", "agency", "agencies", "corporation", "co\\b", "company", "mart", "centre", "center")

    fun of(merchant: String?, body: String, mode: String?, debit: Boolean): String {
        if (!debit) return INCOME
        val m = merchant.orEmpty()
        if (mode == "ATM" || RX_CATEGORIES_0.containsMatchIn(body) && m.isEmpty()) return CASH
        if (m.isNotEmpty()) RULES.firstOrNull { it.second.containsMatchIn(m) }?.let { return it.first }
        RULES.firstOrNull { (cat, r) -> cat != SHOPPING && r.containsMatchIn(body) }?.let { return it.first }
        if (m.isNotEmpty() && (mode == "UPI" || mode == "IMPS" || mode == "NEFT" || mode == "RTGS") &&
            PERSON.matches(m.trim()) && !BUSINESS_WORDS.containsMatchIn(m)
        ) return TRANSFER
        if (m.isEmpty() && mode in setOf("NEFT", "IMPS", "RTGS")) return TRANSFER
        if (RX_CATEGORIES_1.containsMatchIn(body)) return SUBS
        return OTHER
    }

    /** Card bill payments and self transfers aren't real spending. */
    fun countsAsSpending(category: String) = category != CARD && category != INVEST
}

// Compiled once (were rebuilt on every call).
private val RX_CATEGORIES_0 = Regex("""\b(?:atm|cash\s*withdraw)""", RegexOption.IGNORE_CASE)
private val RX_CATEGORIES_1 = Regex("""mandate|autopay|auto-?debit|standing\s*instruction""", RegexOption.IGNORE_CASE)
