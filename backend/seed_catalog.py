"""Ek Indian kirana dukaan me milne wala common saman (naam, brand, unit, MRP).
Catalog me sirf naam + brand + unit + photo. Price/MRP fixed nahi: har dukaan apna price rakhti hai aur kabhi bhi badal sakti hai.
Barcode 'SD0001'.. (seed) - asli barcode scan karne par alag entry banti hai, kuch toot-phoot nahi.
Photo: admin endpoint /api/admin/catalog/fetch-images se (search key ho to) web se aati hai; warna dukaandaar khud laga sakta hai."""

# (category, brand, name, unit, mrp)
_ROWS = """
Atta-Dal-Chawal|Aashirvaad|Shudh Chakki Atta|5 kg|265
Atta-Dal-Chawal|Aashirvaad|Shudh Chakki Atta|10 kg|520
Atta-Dal-Chawal|Pillsbury|Chakki Fresh Atta|5 kg|250
Atta-Dal-Chawal|Fortune|Chakki Fresh Atta|5 kg|245
Atta-Dal-Chawal||Maida|1 kg|50
Atta-Dal-Chawal||Suji (Rava)|1 kg|55
Atta-Dal-Chawal||Besan|1 kg|90
Atta-Dal-Chawal|Tata Sampann|Besan|500 g|55
Atta-Dal-Chawal|India Gate|Basmati Rice Classic|5 kg|600
Atta-Dal-Chawal|Daawat|Basmati Rice Rozana|5 kg|420
Atta-Dal-Chawal||Sona Masoori Rice|5 kg|330
Atta-Dal-Chawal||Chawal (Loose)|1 kg|55
Atta-Dal-Chawal|Tata Sampann|Arhar Dal (Toor)|1 kg|185
Atta-Dal-Chawal|Tata Sampann|Moong Dal|1 kg|160
Atta-Dal-Chawal|Tata Sampann|Chana Dal|1 kg|120
Atta-Dal-Chawal|Tata Sampann|Masoor Dal|1 kg|110
Atta-Dal-Chawal|Tata Sampann|Urad Dal|1 kg|170
Atta-Dal-Chawal||Rajma|1 kg|150
Atta-Dal-Chawal||Kabuli Chana|1 kg|140
Atta-Dal-Chawal||Kala Chana|1 kg|110
Atta-Dal-Chawal||Poha|500 g|40
Atta-Dal-Chawal||Daliya|500 g|40
Atta-Dal-Chawal||Sabudana|500 g|70
Atta-Dal-Chawal||Sugar (Cheeni)|1 kg|50
Atta-Dal-Chawal|Tata|Salt (Namak)|1 kg|28
Atta-Dal-Chawal|Catch|Black Salt (Kala Namak)|200 g|30
Atta-Dal-Chawal||Jaggery (Gud)|500 g|45
Masale|Everest|Turmeric Powder (Haldi)|100 g|30
Masale|Everest|Red Chilli Powder (Lal Mirch)|100 g|55
Masale|Everest|Coriander Powder (Dhaniya)|100 g|32
Masale|Everest|Garam Masala|50 g|60
Masale|Everest|Kitchen King Masala|100 g|75
Masale|Everest|Chaat Masala|50 g|40
Masale|Everest|Meat Masala|50 g|55
Masale|Everest|Pav Bhaji Masala|50 g|55
Masale|MDH|Chana Masala|100 g|70
Masale|MDH|Sambar Masala|100 g|75
Masale|MDH|Kasuri Methi|25 g|35
Masale|MDH|Deggi Mirch|100 g|85
Masale||Jeera (Cumin Seeds)|100 g|60
Masale||Rai (Mustard Seeds)|100 g|20
Masale||Saunf (Fennel)|100 g|35
Masale||Ajwain|100 g|35
Masale||Kali Mirch (Black Pepper)|50 g|55
Masale||Elaichi (Green Cardamom)|10 g|60
Masale||Laung (Cloves)|20 g|40
Masale||Dalchini (Cinnamon)|25 g|25
Masale||Tej Patta (Bay Leaf)|10 g|10
Masale||Hing (Asafoetida)|10 g|20
Masale||Dry Red Chilli (Sukhi Mirch)|100 g|40
Tel-Ghee|Fortune|Sunlite Refined Sunflower Oil|1 L|150
Tel-Ghee|Fortune|Sunlite Refined Sunflower Oil|5 L|730
Tel-Ghee|Fortune|Kachi Ghani Mustard Oil|1 L|170
Tel-Ghee|Saffola|Gold Edible Oil|1 L|200
Tel-Ghee|Dhara|Refined Soyabean Oil|1 L|140
Tel-Ghee|Patanjali|Mustard Oil|1 L|165
Tel-Ghee|Parachute|Coconut Oil|500 ml|220
Tel-Ghee|Amul|Pure Ghee|1 L|650
Tel-Ghee|Amul|Pure Ghee|500 ml|340
Tel-Ghee|Patanjali|Cow Ghee|500 ml|310
Tel-Ghee|Dalda|Vanaspati|1 L|165
Biscuit-Snacks|Parle|Parle-G Biscuit|56 g|5
Biscuit-Snacks|Parle|Parle-G Biscuit|250 g|25
Biscuit-Snacks|Britannia|Good Day Cashew|75 g|10
Biscuit-Snacks|Britannia|Marie Gold|250 g|40
Biscuit-Snacks|Britannia|50-50 Maska Chaska|60 g|10
Biscuit-Snacks|Britannia|Tiger Glucose Biscuit|75 g|10
Biscuit-Snacks|Sunfeast|Dark Fantasy Choco Fills|75 g|40
Biscuit-Snacks|Oreo|Vanilla Creme Biscuit|120 g|35
Biscuit-Snacks|Hide & Seek|Chocolate Chip Cookies|100 g|35
Biscuit-Snacks|Monaco|Salted Biscuit|75 g|10
Biscuit-Snacks|Krackjack|Sweet & Salty Biscuit|60 g|10
Biscuit-Snacks|Lay's|Magic Masala Chips|52 g|20
Biscuit-Snacks|Lay's|Classic Salted Chips|52 g|20
Biscuit-Snacks|Kurkure|Masala Munch|90 g|20
Biscuit-Snacks|Bingo|Mad Angles|72 g|20
Biscuit-Snacks|Haldiram's|Aloo Bhujia|200 g|55
Biscuit-Snacks|Haldiram's|Bhujia Sev|200 g|55
Biscuit-Snacks|Haldiram's|Moong Dal|200 g|55
Biscuit-Snacks|Haldiram's|Navratan Mixture|200 g|60
Biscuit-Snacks|Maggi|2-Minute Masala Noodles|70 g|14
Biscuit-Snacks|Maggi|2-Minute Masala Noodles Family Pack|280 g|56
Biscuit-Snacks|Yippee|Magic Masala Noodles|70 g|14
Biscuit-Snacks|Top Ramen|Curry Noodles|70 g|14
Biscuit-Snacks|Cadbury|Dairy Milk Chocolate|50 g|50
Biscuit-Snacks|Cadbury|5 Star|40 g|20
Biscuit-Snacks|Cadbury|Gems|17 g|10
Biscuit-Snacks|Nestle|KitKat|37 g|20
Biscuit-Snacks|Nestle|Munch|10 g|5
Biscuit-Snacks||Papad|200 g|55
Biscuit-Snacks||Namkeen Mix (Loose)|250 g|60
Chai-Coffee|Tata Tea|Gold Tea|250 g|140
Chai-Coffee|Tata Tea|Premium Tea|250 g|120
Chai-Coffee|Red Label|Tea|250 g|125
Chai-Coffee|Taj Mahal|Tea|250 g|190
Chai-Coffee|Wagh Bakri|Premium Leaf Tea|250 g|135
Chai-Coffee|Society|Tea|250 g|120
Chai-Coffee|Nescafe|Classic Instant Coffee|50 g|165
Chai-Coffee|Bru|Instant Coffee|50 g|150
Chai-Coffee|Bournvita|Health Drink|500 g|245
Chai-Coffee|Horlicks|Classic Malt|500 g|250
Chai-Coffee|Complan|Chocolate|500 g|270
Chai-Coffee|Boost|Health Drink|500 g|245
Cold Drink|Coca-Cola|Cold Drink|750 ml|40
Cold Drink|Coca-Cola|Cold Drink|2.25 L|95
Cold Drink|Pepsi|Cold Drink|750 ml|40
Cold Drink|Thums Up|Cold Drink|750 ml|40
Cold Drink|Sprite|Lemon Drink|750 ml|40
Cold Drink|Fanta|Orange Drink|750 ml|40
Cold Drink|Maaza|Mango Drink|600 ml|40
Cold Drink|Slice|Mango Drink|600 ml|40
Cold Drink|Frooti|Mango Drink|600 ml|35
Cold Drink|Real|Fruit Juice Mixed|1 L|120
Cold Drink|Tropicana|Orange Juice|1 L|120
Cold Drink|Bisleri|Mineral Water|1 L|20
Cold Drink|Kinley|Packaged Drinking Water|1 L|20
Cold Drink|Red Bull|Energy Drink|250 ml|125
Cold Drink|Sting|Energy Drink|250 ml|20
Cold Drink|Rooh Afza|Sharbat|750 ml|150
Doodh-Dairy|Amul|Taaza Toned Milk|500 ml|29
Doodh-Dairy|Amul|Gold Full Cream Milk|500 ml|35
Doodh-Dairy|Mother Dairy|Toned Milk|500 ml|28
Doodh-Dairy|Amul|Butter|100 g|58
Doodh-Dairy|Amul|Butter|500 g|290
Doodh-Dairy|Amul|Cheese Slices|200 g|130
Doodh-Dairy|Amul|Cheese Cube|200 g|135
Doodh-Dairy|Amul|Masti Dahi|400 g|35
Doodh-Dairy|Mother Dairy|Dahi|400 g|35
Doodh-Dairy|Amul|Paneer|200 g|90
Doodh-Dairy|Amul|Fresh Cream|250 ml|70
Doodh-Dairy|Amul|Lassi|200 ml|20
Doodh-Dairy|Amul|Kool Flavoured Milk|200 ml|25
Doodh-Dairy|Nestle|Milkmaid Condensed Milk|400 g|150
Doodh-Dairy|Nestle|Everyday Dairy Whitener|400 g|190
Doodh-Dairy||Eggs (Anda)|6 pcs|50
Doodh-Dairy||Eggs (Anda)|12 pcs|95
Doodh-Dairy||Bread (White)|400 g|45
Doodh-Dairy|Britannia|Brown Bread|400 g|50
Sabun-Safai|Surf Excel|Easy Wash Detergent Powder|1 kg|130
Sabun-Safai|Surf Excel|Matic Liquid|1 L|230
Sabun-Safai|Ariel|Detergent Powder|1 kg|240
Sabun-Safai|Tide|Plus Detergent Powder|1 kg|120
Sabun-Safai|Wheel|Detergent Powder|1 kg|90
Sabun-Safai|Rin|Detergent Bar|250 g|20
Sabun-Safai|Vim|Dishwash Bar|300 g|20
Sabun-Safai|Vim|Dishwash Liquid|500 ml|110
Sabun-Safai|Exo|Dishwash Bar|250 g|20
Sabun-Safai|Harpic|Toilet Cleaner|500 ml|100
Sabun-Safai|Lizol|Floor Cleaner|500 ml|110
Sabun-Safai|Colin|Glass Cleaner|500 ml|100
Sabun-Safai|Domex|Toilet Cleaner|500 ml|90
Sabun-Safai|Comfort|Fabric Conditioner|860 ml|235
Sabun-Safai|Good Knight|Mosquito Liquid Refill|45 ml|80
Sabun-Safai|Hit|Cockroach Spray|400 ml|200
Sabun-Safai|Scotch-Brite|Scrub Pad|3 pcs|40
Sabun-Safai||Phenyl|1 L|70
Sabun-Safai||Garbage Bags|30 pcs|60
Sabun-Safai||Matchbox (Machis)|10 pcs|10
Sabun-Safai||Agarbatti (Incense Sticks)|1 pack|20
Personal Care|Lux|Soap|100 g|40
Personal Care|Lifebuoy|Soap|100 g|35
Personal Care|Dettol|Original Soap|75 g|40
Personal Care|Dove|Cream Beauty Soap|100 g|60
Personal Care|Pears|Soap|100 g|65
Personal Care|Santoor|Soap|100 g|40
Personal Care|Cinthol|Soap|100 g|40
Personal Care|Medimix|Ayurvedic Soap|100 g|45
Personal Care|Colgate|Strong Teeth Toothpaste|200 g|110
Personal Care|Colgate|MaxFresh Toothpaste|150 g|100
Personal Care|Pepsodent|Toothpaste|200 g|105
Personal Care|Dabur|Red Toothpaste|200 g|110
Personal Care|Close-Up|Toothpaste|150 g|100
Personal Care|Colgate|Toothbrush|1 pc|30
Personal Care|Clinic Plus|Shampoo|175 ml|105
Personal Care|Head & Shoulders|Anti-Dandruff Shampoo|180 ml|190
Personal Care|Sunsilk|Shampoo|180 ml|120
Personal Care|Chik|Shampoo Sachet|1 pc|2
Personal Care|Parachute|Hair Oil|200 ml|90
Personal Care|Dabur Amla|Hair Oil|200 ml|100
Personal Care|Fair & Lovely|Face Cream|50 g|100
Personal Care|Vaseline|Petroleum Jelly|85 g|80
Personal Care|Nivea|Body Lotion|200 ml|230
Personal Care|Gillette|Guard Razor|1 pc|25
Personal Care|Gillette|Shaving Foam|200 g|210
Personal Care|Whisper|Sanitary Pads|7 pcs|45
Personal Care|Stayfree|Sanitary Pads|7 pcs|45
Personal Care|Dettol|Hand Wash|200 ml|99
Personal Care|Dettol|Antiseptic Liquid|250 ml|135
Personal Care|Savlon|Antiseptic Liquid|200 ml|95
Personal Care|Vicks|Vaporub|10 ml|55
Personal Care|Zandu|Balm|8 ml|50
Personal Care|Moov|Pain Relief Cream|15 g|90
Personal Care|Band-Aid|Bandage|10 pcs|40
Personal Care|Kajal|Eye Kajal|1 pc|60
Anya|Maggi|Tomato Ketchup|500 g|105
Anya|Kissan|Tomato Ketchup|500 g|105
Anya|Kissan|Mixed Fruit Jam|500 g|165
Anya|Maggi|Hot & Sweet Chilli Sauce|400 g|110
Anya|Kissan|Soya Sauce|200 ml|60
Anya|Veeba|Mayonnaise|250 g|115
Anya|Tops|Green Chilli Sauce|200 g|45
Anya|Mother's Recipe|Mixed Pickle|400 g|130
Anya|Priya|Mango Pickle|400 g|110
Anya|Nutella|Hazelnut Spread|350 g|390
Anya|Dabur|Honey|250 g|130
Anya|Dabur|Chyawanprash|500 g|235
Anya|Kellogg's|Corn Flakes|500 g|230
Anya|Quaker|Oats|1 kg|200
Anya|Saffola|Masala Oats|39 g|20
Anya||Peanuts (Moongfali)|500 g|90
Anya||Almonds (Badam)|250 g|230
Anya||Cashew (Kaju)|250 g|260
Anya||Raisins (Kishmish)|250 g|90
Anya||Dates (Khajoor)|500 g|140
Anya||Coconut (Nariyal)|1 pc|35
Anya||Tamarind (Imli)|250 g|45
Anya|Eveready|AA Battery|4 pcs|40
Anya|Duracell|AAA Battery|2 pcs|55
Anya||Candle (Mombatti)|6 pcs|30
Anya||Aluminium Foil|9 m|55
Anya||Tissue Paper|1 pack|40
Anya||Pen (Ball Pen)|1 pc|10
Anya||Notebook|1 pc|40
Anya|Fevikwik|Super Glue|1 g|10
Anya||Safety Pin|1 pack|10
""".strip().splitlines()

_OLD_ROWS = []
for _i, _l in enumerate(_ROWS, start=1):
    cat, brand, name, unit, mrp = _l.split("|")
    _OLD_ROWS.append(("SD%04d" % _i, name.strip(), (brand.strip() or None), unit.strip(), cat.strip(), 0))   # MRP/price dukaan khud rakhti hai (har dukaan ka alag)


# ======================================================================================
# Bada catalog (~2000): brand x product x size ke real combinations. Barcode "SG"+hash => order badalne par bhi stable.
# Sab entries sirf *suggestion* hain: dukaandaar sirf wahi add karta hai jo uske paas ho; price/stock dukaan ka apna.
# ======================================================================================
import hashlib as _h


def _g(cat, brands, items, sizes, cap=None):
    """brands x items x sizes ka cross-product; cap ho to barabar doori par chuna hua (stable) hissa."""
    out = []
    for b in brands:
        for it in items:
            for sz in sizes:
                out.append((cat, b, it, sz))
    if cap and len(out) > cap:
        out = [out[int(i * len(out) / cap)] for i in range(cap)]
    return out


def _lines(cat, text):
    """'Brand|Naam|size1,size2' lines."""
    out = []
    for ln in text.strip().splitlines():
        ln = ln.strip()
        if not ln:
            continue
        b, n, sz = ln.split("|")
        for s_ in sz.split(","):
            out.append((cat, b.strip(), n.strip(), s_.strip()))
    return out


_X = []
AD, MS, TG, BS, CC, CD, DD, SS, PC, AN = ("Atta-Dal-Chawal", "Masale", "Tel-Ghee", "Biscuit-Snacks", "Chai-Coffee",
                                           "Cold Drink", "Doodh-Dairy", "Sabun-Safai", "Personal Care", "Anya")

# ---------------- Atta / chawal / dal ----------------
_X += _g(AD, ["Aashirvaad", "Pillsbury", "Fortune", "Patanjali", "Annapurna", "Shakti Bhog", "Rajdhani", "Nature Fresh", "Tata Sampann", "24 Mantra Organic"],
         ["Chakki Atta"], ["1 kg", "5 kg", "10 kg"], cap=15)
_X += _g(AD, ["Aashirvaad", "Fortune", "Patanjali"], ["Multigrain Atta", "Whole Wheat Atta"], ["1 kg", "5 kg"], cap=8)
_X += _g(AD, ["India Gate", "Daawat", "Kohinoor", "Fortune", "Tilda", "Lal Qilla", "Aeroplane", "Tata Sampann", "Patanjali", "Dawat", "Royal"],
         ["Basmati Rice", "Basmati Rice Classic", "Basmati Rice Super"], ["1 kg", "5 kg"], cap=30)
_X += _g(AD, ["Fortune", "Tata Sampann", "Patanjali", "24 Mantra Organic", "Rajdhani"], ["Sona Masoori Rice", "Idli Rice", "Brown Rice", "Parboiled Rice"], ["1 kg", "5 kg"], cap=16)
_X += _g(AD, ["Tata Sampann", "Fortune", "Patanjali", "24 Mantra Organic", "Rajdhani", "Organic Tattva", "Pro Nature", "Annapurna"],
         ["Arhar Dal (Toor)", "Moong Dal", "Moong Dal Chilka", "Moong Dal Dhuli", "Chana Dal", "Masoor Dal", "Masoor Dal Whole", "Urad Dal", "Urad Dal Dhuli", "Urad Dal Whole",
          "Rajma Chitra", "Rajma Jammu", "Kabuli Chana", "Kala Chana", "Green Moong Whole", "Lobia (Black Eyed Peas)", "Matar Dal", "Dry Peas White", "Dry Peas Green", "Soya Chunks"],
         ["500 g", "1 kg"], cap=80)
_X += _g(AD, ["Rajdhani", "Patanjali", "Tata Sampann"], ["Besan"], ["500 g", "1 kg", "5 kg"], cap=6)
_X += _g(AD, ["Rajdhani", "Patanjali", "Fortune", "Aashirvaad"], ["Maida", "Suji (Rava)", "Sooji Fine", "Daliya", "Rice Flour", "Corn Flour", "Bajra Atta", "Jowar Atta", "Ragi Atta", "Makki Atta", "Singhare Atta", "Kuttu Atta", "Ragi Flour"], ["500 g", "1 kg"], cap=26)
_X += _g(AD, ["", "Tata Sampann", "Kellogg's", "Mohan"], ["Poha Thick", "Poha Thin", "Sabudana", "Sabudana Medium", "Murmura (Puffed Rice)", "Vermicelli (Seviyan)", "Roasted Vermicelli", "Chiwda", "Wheat Bran"], ["200 g", "500 g", "1 kg"], cap=26)
_X += _g(AD, ["Madhur", "Uttam", "Parry's", "Dhampur", "Trust", "Tata", "Patanjali", "Dhara", "Balaji"], ["Sugar (Cheeni)"], ["1 kg", "5 kg"], cap=10)
_X += _g(AD, ["Tata", "Aashirvaad", "Catch", "Patanjali", "Annapurna", "Nature Fresh", "Rajdhani"], ["Iodised Salt", "Rock Salt (Sendha Namak)", "Black Salt (Kala Namak)", "Free Flow Salt"], ["200 g", "1 kg"], cap=16)
_X += _g(AD, ["", "Organic India", "Patanjali", "Dabur"], ["Jaggery (Gud)", "Jaggery Powder", "Mishri (Rock Sugar)", "Brown Sugar", "Sugar Cubes"], ["250 g", "500 g", "1 kg"], cap=14)
_X += _g(AD, ["", "Tata Sampann", "Fortune"], ["Chana Sattu", "Mixed Sprouts", "Wheat Flakes", "Mixed Dal", "Khichdi Mix"], ["500 g", "1 kg"])

# ---------------- Masale ----------------
_spice = ["Turmeric Powder (Haldi)", "Red Chilli Powder (Lal Mirch)", "Coriander Powder (Dhaniya)", "Cumin Powder (Jeera)", "Garam Masala", "Chaat Masala",
          "Kitchen King Masala", "Sabji Masala", "Chana Masala", "Meat Masala", "Chicken Masala", "Pav Bhaji Masala", "Sambar Masala", "Rasam Powder",
          "Biryani Masala", "Tandoori Masala", "Amchur (Dry Mango Powder, cap=8)", "Black Pepper Powder", "Kasuri Methi", "Paneer Masala", "Fish Curry Masala", "Egg Curry Masala",
          "Rajma Masala", "Chole Masala", "Jaljeera Masala", "Tea Masala", "Pani Puri Masala", "Kashmiri Mirch Powder", "Dal Fry Masala", "Shahi Paneer Masala"]
_X += _g(MS, ["Everest", "MDH", "Catch", "Badshah", "Eastern", "Suhana", "Shan", "Patanjali", "Tata Sampann", "Ramdev", "Aachi"], _spice, ["50 g", "100 g", "200 g"], cap=110)
_X += _g(MS, ["", "Tata Sampann", "Everest"], ["Cumin Seeds (Jeera)", "Mustard Seeds (Rai)", "Fennel Seeds (Saunf)", "Carom Seeds (Ajwain)", "Fenugreek Seeds (Methi Dana)", "Coriander Seeds (Sabut Dhaniya)", "Black Pepper (Sabut Kali Mirch)",
                          "Green Cardamom (Elaichi)", "Black Cardamom (Badi Elaichi)", "Cloves (Laung)", "Cinnamon (Dalchini)", "Bay Leaf (Tej Patta)", "Star Anise (Chakra Phool)", "Nutmeg (Jaiphal)", "Mace (Javitri)", "Poppy Seeds (Khus Khus)",
                          "Sesame Seeds (Til)", "Dry Red Chilli (Sabut Lal Mirch)", "Asafoetida (Hing)", "Dried Ginger (Saunth)", "Kalonji (Nigella Seeds)", "Dry Mango Slices", "Turmeric Whole", "Stone Flower (Dagad Phool)", "Saffron (Kesar)"],
         ["10 g", "50 g", "100 g", "200 g"], cap=44)
_X += _g(MS, ["LG", "Catch", "Patanjali", "Hing Gold"], ["Hing (Asafoetida) Powder", "Compounded Hing"], ["10 g", "25 g", "50 g"], cap=8)
_X += _g(MS, ["Tata Sampann", "Everest", "MDH", "Catch"], ["Soup Masala", "Sandwich Masala", "Salad Masala", "Peri Peri Masala", "Chilli Flakes", "Oregano", "Mixed Herbs", "Pizza Seasoning"], ["25 g", "50 g"], cap=14)

# ---------------- Tel / ghee ----------------
_X += _g(TG, ["Fortune", "Saffola", "Dhara", "Patanjali", "Gemini", "Freedom", "Sundrop", "Engine", "Emami Healthy & Tasty", "Nature Fresh", "Rath", "Kisan Kachi Ghani"],
         ["Refined Sunflower Oil", "Refined Soyabean Oil", "Refined Palm Oil", "Groundnut Oil", "Cottonseed Oil", "Rice Bran Oil", "Blended Oil", "Kachi Ghani Mustard Oil"],
         ["500 ml", "1 L", "5 L"], cap=60)
_X += _g(TG, ["Parachute", "Patanjali", "KLF Coconad", "Nihar Naturals", "Dabur", "Sri Sri Tattva", "Marico Kera", "Organic India"], ["Coconut Oil"], ["200 ml", "500 ml", "1 L"], cap=12)
_X += _g(TG, ["Figaro", "Borges", "Del Monte", "Disano", "Leonardo", "Saffola"], ["Olive Oil Extra Virgin", "Olive Oil Pomace", "Olive Oil"], ["250 ml", "500 ml", "1 L"], cap=14)
_X += _g(TG, ["Amul", "Patanjali", "Mother Dairy", "Gowardhan", "Nandini", "Verka", "Madhusudan", "Anik", "Gokul", "Sudha", "Aavin", "Milky Mist", "Baba Ramdev Cow", "Saras", "Parag"],
         ["Pure Ghee", "Cow Ghee", "Desi Ghee"], ["200 ml", "500 ml", "1 L", "5 L"], cap=48)
_X += _g(TG, ["Dalda", "Rath", "Gemini"], ["Vanaspati"], ["500 g", "1 kg", "5 kg"], cap=6)
_X += _g(TG, ["", "Fortune", "Patanjali"], ["Sesame Oil (Til Tel)", "Castor Oil (Arandi Tel)", "Almond Oil", "Linseed Oil"], ["100 ml", "200 ml", "500 ml"], cap=8)

# ---------------- Biscuit / snacks ----------------
_X += _lines(BS, """
Parle|Parle-G Gold Biscuit|56 g,100 g,200 g,800 g
Parle|Hide & Seek Chocolate Chip|50 g,100 g,200 g
Parle|Hide & Seek Fab Bourbon|100 g
Parle|Monaco Classic Regular|50 g,100 g,200 g
Parle|Krackjack Original|60 g,120 g,200 g
Parle|Marie Biscuit|75 g,250 g
Parle|Milk Shakti|100 g,200 g
Parle|20-20 Cashew Cookies|50 g,100 g
Parle|Happy Happy Choco-Chip Cookies|60 g
Parle|Melody Chocolate Toffee|50 g,200 g
Parle|Kismi Toffee Bar|38 g
Parle|Mango Bite|200 g
Parle|Poppins|50 g
Britannia|Good Day Butter|50 g,100 g,200 g
Britannia|Good Day Cashew|50 g,100 g,200 g
Britannia|Good Day Pista Badam|75 g,200 g
Britannia|Good Day Choco Chip|75 g,150 g
Britannia|Marie Gold|50 g,120 g,250 g,500 g
Britannia|Bourbon Chocolate Cream|60 g,100 g,150 g
Britannia|Jim Jam|50 g,100 g,150 g
Britannia|Treat Chocolate Cream|50 g,100 g
Britannia|NutriChoice Digestive|100 g,250 g
Britannia|NutriChoice Oats Cookies|75 g
Britannia|Milk Bikis|50 g,100 g,200 g
Britannia|Little Hearts|40 g,75 g
Britannia|Pure Magic Chocolush|50 g,100 g
Britannia|50-50 Sweet & Salty|60 g,120 g,200 g
Britannia|50-50 Maska Chaska|60 g,120 g
Britannia|Tiger Krunch Chocochip|50 g,100 g
Britannia|Tiger Glucose|50 g,100 g,200 g
Britannia|Cheese Cracker|60 g
Britannia|Rusk Toast|200 g
Britannia|Cake Plum|50 g
Britannia|Gobbles Cake|65 g
Britannia|Winkin Cow Cake|45 g
Britannia|Bread Brown|400 g
Britannia|Bread Sandwich|400 g
Sunfeast|Dark Fantasy Choco Fills|75 g,150 g,300 g
Sunfeast|Dark Fantasy Choco Creme|75 g
Sunfeast|Mom's Magic Cashew & Almond|60 g,120 g
Sunfeast|Marie Light|60 g,250 g
Sunfeast|Glucose|100 g,200 g
Sunfeast|Bounce Creme|60 g
Sunfeast|Yippee Noodles Magic Masala|70 g,280 g
Sunfeast|Yippee Noodles Classic Masala|70 g
Sunfeast|Farmlite Digestive|100 g,200 g
Sunfeast|Biscafe|75 g
Sunfeast|Wonderz Cookies|60 g
Cadbury|Dairy Milk Chocolate|13 g,26 g,50 g,110 g
Cadbury|Dairy Milk Silk|60 g,150 g
Cadbury|Dairy Milk Fruit & Nut|36 g,80 g
Cadbury|Dairy Milk Crackle|36 g
Cadbury|5 Star Chocolate|22 g,40 g
Cadbury|Perk|13 g,24 g
Cadbury|Gems|17 g,36 g
Cadbury|Bournville Dark Chocolate|80 g
Cadbury|Celebrations Gift Pack|118 g,190 g
Cadbury|Eclairs Toffee|30 g
Cadbury|Oreo Biscuit|45 g,120 g,150 g
Cadbury|Bournvita Biscuit|100 g
Nestle|KitKat|18 g,37 g
Nestle|Munch|10 g,23 g
Nestle|Milky Bar|13 g,25 g
Nestle|Bar One|13 g,25 g
Nestle|Maggi 2-Minute Noodles Masala|70 g,140 g,280 g,560 g
Nestle|Maggi Atta Noodles|72 g,290 g
Nestle|Maggi Chicken Noodles|70 g
Nestle|Maggi Cuppa Noodles|70 g
Nestle|Maggi Pazzta Cheesy Pasta|65 g
Nestle|Maggi Masala-ae-Magic|6 g,72 g
Nestle|Maggi Hot & Sweet Tomato Chilli Sauce|200 g,400 g,1 kg
Nestle|Maggi Rich Tomato Ketchup|90 g,500 g,1 kg
Nestle|Maggi Soupy Noodles|68 g
Haldiram's|Aloo Bhujia|40 g,200 g,400 g,1 kg
Haldiram's|Bhujia Sev|40 g,200 g,400 g
Haldiram's|Moong Dal|35 g,200 g,400 g
Haldiram's|Navratan Mixture|45 g,200 g,400 g
Haldiram's|Khatta Meetha|200 g,400 g
Haldiram's|Punjabi Tadka|200 g,400 g
Haldiram's|Peanut Masala|200 g
Haldiram's|Soan Papdi|250 g,500 g
Haldiram's|Rasgulla Tin|500 g,1 kg
Haldiram's|Gulab Jamun Tin|500 g,1 kg
Haldiram's|Kaju Katli|250 g,500 g
Haldiram's|Aloo Lachha|200 g
Haldiram's|Papdi|200 g
Haldiram's|Ratlami Sev|200 g,400 g
Haldiram's|Sev Bhujia|200 g
Haldiram's|Chana Jor Garam|200 g
Haldiram's|Roasted Cashew|100 g
Haldiram's|Salted Cashew|100 g
Haldiram's|Instant Poha|80 g
Lay's|India's Magic Masala|13 g,28 g,52 g,90 g
Lay's|American Style Cream & Onion|13 g,28 g,52 g,90 g
Lay's|Classic Salted|13 g,28 g,52 g,90 g
Lay's|Spanish Tomato Tango|28 g,52 g
Lay's|Chile Limon|28 g,52 g
Lay's|Maxx Flamin' Hot|50 g
Kurkure|Masala Munch|20 g,40 g,90 g,115 g
Kurkure|Green Chutney Rajasthani Style|40 g,90 g
Kurkure|Naughty Tomatao|40 g
Kurkure|Chilli Chatka|40 g,90 g
Kurkure|Solid Masti|40 g
Kurkure|Puffcorn Yummy Cheese|30 g,60 g
Uncle Chipps|Plain Salted|25 g,50 g,100 g
Uncle Chipps|Spicy Treat|25 g,50 g
Bingo|Mad Angles Achaari Masti|20 g,40 g,72 g
Bingo|Mad Angles Tomato Madness|40 g,72 g
Bingo|Tedhe Medhe Masala Tadka|40 g,90 g
Bingo|Original Style Salt & Pepper|25 g,50 g
Bingo|Potato Chips Masala|40 g
Doritos|Nacho Cheese|30 g,60 g
Pringles|Original|42 g,107 g
Pringles|Sour Cream & Onion|42 g,107 g
Act II|Popcorn Butter|30 g
Act II|Popcorn Classic Salted|30 g
Too Yumm|Multigrain Chips|25 g,50 g
Balaji|Wafers Masala Masti|35 g,100 g,200 g
Balaji|Wafers Simply Salted|35 g,100 g,200 g
Balaji|Crunchex Chatpata|40 g,100 g
Balaji|Ratlami Sev|40 g,200 g
Balaji|Aloo Sev|40 g,200 g
Prataap|Namkeen Mix|200 g,400 g
Bikano|Aloo Bhujia|200 g,400 g
Bikano|Bikaneri Bhujia|200 g,400 g
Bikano|Moong Dal|200 g
Bikaji|Bhujia|200 g,400 g,1 kg
Bikaji|Moong Dal|200 g,400 g
Bikaji|Aloo Bhujia|200 g
Bikaji|Papad|200 g
Bikaji|Navrattan Mix|200 g
Bikaji|Kaju Katli|250 g
Lijjat|Papad Urad|200 g,500 g
Lijjat|Papad Moong|200 g
Lijjat|Papad Masala|200 g
Lijjat|Papad Punjabi|200 g
Sunrise|Fryums Wheel|100 g
Sundrop|Peanut Butter Creamy|340 g,924 g
Sundrop|Peanut Butter Crunchy|340 g,924 g
Pintola|Peanut Butter Creamy|350 g,1 kg
MyFitness|Peanut Butter Chocolate|340 g
Yoga Bar|Muesli|400 g
Yoga Bar|Protein Bar|60 g
Rite Bite|Max Protein Bar|67 g
Kellogg's|Corn Flakes|250 g,500 g,875 g
Kellogg's|Chocos|125 g,375 g,700 g
Kellogg's|Chocos Fills|250 g
Kellogg's|Muesli Fruit & Nut|500 g
Kellogg's|Oats|400 g,900 g
Kellogg's|Special K|390 g
Kellogg's|Honey Loops|300 g
Quaker|Oats|400 g,1 kg,1.5 kg
Quaker|Instant Oats|200 g
Saffola|Oats|400 g,1 kg
Saffola|Masala Oats Classic|39 g,500 g
Saffola|Masala Oats Veggie Twist|39 g
Bagrry's|Oats|500 g,1 kg
Bagrry's|Muesli Crunchy|500 g
Mohan|Mix Dry Fruits|200 g
Cremica|Cream Biscuit|100 g
Cremica|Bourbon|100 g
Priyagold|Cream Biscuit|100 g
Priyagold|Butter Delite|100 g
Priyagold|Classic Marie|200 g
Anmol|Cream Biscuit|100 g
Anmol|Marie|200 g
Unibic|Choco Chip Cookies|75 g,150 g
Unibic|Butter Cookies|75 g,150 g
Karachi Bakery|Fruit Biscuits|400 g
Karachi Bakery|Osmania Biscuit|400 g
Dukes|Waffy Wafer|50 g
Dukes|Cream Wafer|50 g
Elite|Cake|40 g
Mondelez|Tang Orange|500 g
Mondelez|Bubbaloo|1 pc
Perfetti|Alpenliebe Caramel|5 g
Perfetti|Center Fresh|1 pc
Perfetti|Happydent White|1 pc
Perfetti|Chlormint|1 pc
Perfetti|Mentos Fresh|1 pc
Perfetti|Big Babol|1 pc
Pulse|Candy Mango|1 pc
Pulse|Candy Kaccha Aam|1 pc
Candyman|Lollipop|1 pc
Mr. Fantasy|Chocolate Bar|1 pc
Ferrero|Rocher|3 pcs,16 pcs
Ferrero|Kinder Joy|20 g
Hershey's|Kisses|100 g
Hershey's|Chocolate Syrup|623 g
Amul|Dark Chocolate|40 g,150 g
Amul|Milk Chocolate|40 g
Amul|Fruit & Nut Chocolate|40 g
""")

# ---------------- Chai / coffee / health drinks ----------------
_X += _g(CC, ["Tata Tea", "Red Label", "Taj Mahal", "Wagh Bakri", "Society", "Brooke Bond", "Lipton", "Tetley", "Girnar", "Duncan's", "Mohini", "Tez", "Chai Point", "Hindustan", "Vahdam"],
         ["Gold Tea", "Premium Tea", "Leaf Tea", "Dust Tea", "Elaichi Tea", "Masala Tea", "Ginger Tea"], ["100 g", "250 g", "500 g", "1 kg"], cap=48)
_X += _g(CC, ["Lipton", "Tetley", "Wagh Bakri", "Twinings", "Taj Mahal", "Society", "Tata Tea"], ["Green Tea Bags", "Lemon Green Tea Bags", "Tulsi Green Tea Bags", "Honey Lemon Green Tea Bags", "Masala Chai Bags"], ["10 bags", "25 bags", "100 bags"], cap=22)
_X += _g(CC, ["Nescafe", "Bru", "Continental", "Davidoff", "Tata Coffee Grand", "Sunrise", "Narasu's", "Cothas", "Levista", "Blue Tokai"],
         ["Instant Coffee", "Classic Instant Coffee", "Gold Instant Coffee", "Filter Coffee", "Roast & Ground Coffee"], ["25 g", "50 g", "100 g", "200 g"], cap=28)
_X += _g(CC, ["Nescafe", "Bru"], ["Sunrise Premium Instant Coffee", "Cold Coffee Mix", "3-in-1 Coffee Sachet"], ["1 pc", "10 pcs"], cap=4)
_X += _g(CC, ["Bournvita", "Horlicks", "Complan", "Boost", "Protinex", "Pediasure", "Ensure", "Milo", "Dabur Vita"],
         ["Health Drink Chocolate", "Health Drink Classic Malt", "Health Drink Kesar Badam", "Health Drink Elaichi"], ["200 g", "500 g", "1 kg"], cap=28)
_X += _g(CC, ["Nestle", "Everyday", "Amul", "Mother Dairy", "Rich's"], ["Milk Powder", "Dairy Whitener"], ["200 g", "400 g", "1 kg"], cap=8)
_X += _g(CC, ["Rooh Afza", "Dabur", "Patanjali", "Kissan", "Hamdard", "Real"], ["Sharbat", "Gulab Sharbat", "Khus Sharbat", "Thandai Syrup", "Orange Squash", "Mango Squash", "Lemon Squash"], ["500 ml", "750 ml"], cap=22)
_X += _g(CC, ["Glucon-D", "Electral", "Tang", "Zingo", "Rasna", "Jaljeera Instant"], ["Orange Instant Drink", "Lemon Instant Drink", "Mango Instant Drink", "Glucose Powder"], ["100 g", "500 g", "1 kg"], cap=14)
_X += _g(CC, ["Vadilal", "Gits", "MTR", "Haldiram's", "Mother's Recipe", "Tata Sampann"], ["Gulab Jamun Mix", "Rasgulla Tin", "Instant Dosa Mix", "Idli Mix", "Upma Mix", "Khaman Dhokla Mix"], ["200 g", "500 g"], cap=14)

# ---------------- Cold drinks / juice / water ----------------
_X += _g(CD, ["Coca-Cola", "Pepsi", "Thums Up", "Sprite", "Fanta", "7UP", "Mirinda", "Limca", "Mountain Dew", "Miranda Lemon", "Campa Cola", "Maaza", "Slice", "Frooti", "Appy Fizz", "Paper Boat", "Mazza", "Sosyo", "Jeera Masala Soda", "Bovonto", "Kalimark Bovonto"],
         ["Cold Drink"], ["200 ml", "250 ml", "330 ml", "600 ml", "750 ml", "1.25 L", "2 L", "2.25 L"], cap=64)
_X += _g(CD, ["Real", "Tropicana", "Paper Boat", "B Natural", "Dabur Real", "Minute Maid", "Raw Pressery", "Hell Energy"], ["Mixed Fruit Juice", "Orange Juice", "Apple Juice", "Mango Juice", "Guava Juice", "Pomegranate Juice", "Litchi Juice", "Pineapple Juice", "Cranberry Juice", "Grape Juice"],
         ["200 ml", "1 L"], cap=40)
_X += _g(CD, ["Paper Boat", "B Natural"], ["Aamras", "Jaljeera", "Aam Panna", "Kokum", "Anar", "Neer Mor", "Chikki Mix"], ["150 ml", "250 ml"], cap=8)
_X += _g(CD, ["Bisleri", "Kinley", "Aquafina", "Himalayan", "Bailley", "Rail Neer", "Oxyrich", "Evian", "Vedica", "Tata Copper Plus", "Aava", "Catch"], ["Packaged Drinking Water", "Mineral Water"], ["500 ml", "1 L", "2 L", "5 L", "20 L"], cap=34)
_X += _g(CD, ["Bisleri", "Kinley", "Schweppes", "Aquafina"], ["Club Soda", "Soda Water", "Tonic Water"], ["300 ml", "750 ml"], cap=8)
_X += _g(CD, ["Red Bull", "Monster", "Sting", "Hell", "Cloud 9", "Burn", "Gatorade", "Powerade"], ["Energy Drink", "Sports Drink"], ["250 ml", "350 ml", "500 ml"], cap=14)
_X += _g(CD, ["Amul", "Mother Dairy", "Nandini", "Gokul", "Britannia", "Cavin's", "Chitale", "Hershey's", "Epigamia"], ["Milkshake Chocolate", "Milkshake Strawberry", "Milkshake Mango", "Kool Badam", "Kool Kesar", "Kool Cafe", "Lassi Sweet", "Lassi Mango", "Buttermilk (Chaas) Masala", "Chhach"], ["180 ml", "200 ml", "1 L"], cap=44)
_X += _g(CD, ["Vadilal", "Amul", "Kwality Walls", "Mother Dairy", "Havmor", "Baskin Robbins", "Naturals", "Arun", "Ibaco", "Creambell"],
         ["Ice Cream Vanilla", "Ice Cream Chocolate", "Ice Cream Strawberry", "Ice Cream Butterscotch", "Ice Cream Mango", "Kulfi", "Cassata", "Family Pack Ice Cream"], ["100 ml", "500 ml", "1 L"], cap=44)

# ---------------- Doodh / dairy / bread / eggs ----------------
_X += _g(DD, ["Amul", "Mother Dairy", "Nandini", "Gokul", "Warana", "Sudha", "Aavin", "Saras", "Verka", "Parag", "Heritage", "Vijaya", "Milma", "Chitale", "Dodla", "Gowardhan"],
         ["Toned Milk", "Full Cream Milk", "Double Toned Milk", "Standard Milk", "Cow Milk"], ["200 ml", "500 ml", "1 L"], cap=56)
_X += _g(DD, ["Amul", "Mother Dairy", "Nestle", "Britannia", "Epigamia", "Gowardhan", "Nandini", "Milky Mist", "Heritage", "Verka", "Gokul"],
         ["Dahi (Curd)", "Masti Dahi", "Greek Yogurt Plain", "Greek Yogurt Strawberry", "Mishti Doi", "Flavoured Yogurt Mango", "Low Fat Curd", "Probiotic Curd"], ["100 g", "200 g", "400 g", "1 kg"], cap=54)
_X += _g(DD, ["Amul", "Mother Dairy", "Britannia", "Gowardhan", "Nandini", "Go", "Sapphire", "Verka", "Milky Mist"], ["Paneer", "Malai Paneer", "Low Fat Paneer", "Tofu"], ["200 g", "500 g", "1 kg"], cap=28)
_X += _g(DD, ["Amul", "Britannia", "Mother Dairy", "Go", "Gowardhan", "Nandini", "Verka"], ["Butter Salted", "Butter Unsalted", "Table Butter", "White Butter (Makhan)"], ["100 g", "200 g", "500 g"], cap=22)
_X += _g(DD, ["Amul", "Britannia", "Go", "Mother Dairy", "Nandini", "Kraft", "Milky Mist"], ["Cheese Slices", "Cheese Spread", "Cheese Cubes", "Processed Cheese Block", "Mozzarella Cheese", "Cheese Spread Pepper", "Cheese Spread Garlic", "Pizza Cheese"], ["100 g", "200 g", "400 g", "1 kg"], cap=44)
_X += _g(DD, ["Amul", "Mother Dairy", "Nandini", "Tasty Treat"], ["Fresh Cream", "Whipping Cream", "Cooking Cream"], ["200 ml", "1 L"], cap=8)
_X += _g(DD, ["Amul", "Nestle", "Mother Dairy", "Gowardhan"], ["Condensed Milk", "Milkmaid", "Khoya", "Rabri"], ["200 g", "400 g"], cap=8)
_X += _g(DD, ["Britannia", "Modern", "English Oven", "Harvest Gold", "Bonn", "Winkies", "Gardenia", "Hindustan Bakery"], ["White Bread", "Brown Bread", "Sandwich Bread", "Whole Wheat Bread", "Multigrain Bread", "Milk Bread", "Pav Bun", "Burger Bun", "Fruit Bread"], ["200 g", "400 g", "600 g"], cap=38)
_X += _g(DD, ["", "Keggs", "Suguna", "Eggoz", "Happy Hens"], ["Eggs Brown", "Eggs White", "Farm Fresh Eggs", "Free Range Eggs"], ["6 pcs", "12 pcs", "30 pcs"], cap=12)
_X += _g(DD, ["Sumeru", "McCain", "Safal", "Mother Dairy", "Godrej Yummiez", "Venky's", "Licious"], ["Frozen Green Peas", "Frozen Sweet Corn", "French Fries", "Aloo Tikki", "Veg Nuggets", "Frozen Mixed Veg", "Chicken Nuggets", "Frozen Paratha", "Frozen Naan"], ["200 g", "500 g", "1 kg"], cap=32)
_X += _g(DD, ["Mother Dairy", "Safal", "Amul"], ["Frozen Peas", "Frozen Corn", "Frozen Matar"], ["500 g", "1 kg"], cap=6)

# ---------------- Sabun safai / ghar ----------------
_X += _g(SS, ["Surf Excel", "Ariel", "Tide", "Wheel", "Rin", "Ghadi", "Nirma", "Henko", "Fena", "Patanjali", "Active Wheel", "Genteel", "Ujala", "Robin", "Comfort", "Safed"],
         ["Detergent Powder", "Detergent Powder Lemon", "Detergent Powder Matic Top Load", "Detergent Powder Front Load", "Detergent Powder Easy Wash"], ["500 g", "1 kg", "2 kg", "4 kg"], cap=50)
_X += _g(SS, ["Surf Excel", "Ariel", "Tide", "Rin", "Comfort", "Genteel", "Ezee", "Fena", "Safewash", "Henko", "Vanish"], ["Liquid Detergent", "Matic Liquid Front Load", "Matic Liquid Top Load", "Fabric Conditioner", "Stain Remover Liquid", "Stain Remover Powder"], ["200 ml", "500 ml", "1 L", "2 L"], cap=34)
_X += _g(SS, ["Rin", "Wheel", "Surf Excel", "Ghadi", "Fena", "Nirma", "Tide", "Ariel"], ["Detergent Bar", "Detergent Cake", "Washing Bar"], ["150 g", "250 g", "500 g"], cap=16)
_X += _g(SS, ["Vim", "Exo", "Pril", "Patanjali", "Sunlight", "Fena", "Genteel", "Safewash", "Prill"], ["Dishwash Bar", "Dishwash Liquid", "Dishwash Gel Lemon", "Dishwash Gel Activ", "Dishwash Powder", "Dishwash Gel", "Dishwash Liquid Refill"], ["100 g", "250 g", "500 ml", "750 ml", "1 L", "2 L"], cap=48)
_X += _g(SS, ["Harpic", "Domex", "Lizol", "Colin", "Dettol", "Sanifresh", "Odonil", "Patanjali", "Mr. Muscle", "Pril", "Toilex", "Easy-Off", "Cif", "Bref"], ["Toilet Cleaner", "Floor Cleaner", "Floor Cleaner Citrus", "Floor Cleaner Lavender", "Glass Cleaner", "Bathroom Cleaner", "Kitchen Cleaner", "Disinfectant Surface Cleaner", "Drain Cleaner", "Toilet Cleaner Power Plus"], ["200 ml", "500 ml", "1 L", "2 L"], cap=50)
_X += _g(SS, ["Good Knight", "All Out", "Mortein", "Hit", "Baygon", "Odomos", "Moscow", "Kala Hit", "Goodnight", "Maxo", "Jet", "Raid", "Aerol"],
         ["Mosquito Liquid Refill", "Mosquito Coil", "Mosquito Mat", "Cockroach Spray", "Mosquito Spray", "Mosquito Repellent Cream", "Mosquito Patch", "Ant Chalk", "Lizard Repellent", "Insect Killer Spray", "Mosquito Racket"], ["1 pc", "45 ml", "400 ml", "10 pcs"], cap=42)
_X += _g(SS, ["Odonil", "Ambi Pur", "Godrej Aer", "Air Wick", "Glade", "Fresh Spray", "Colgate Zing"], ["Room Freshener Lavender", "Room Freshener Jasmine", "Room Freshener Lemon", "Air Freshener Spray", "Toilet Freshener Block", "Car Air Freshener"], ["50 g", "75 g", "250 ml"], cap=16)
_X += _g(SS, ["Scotch-Brite", "Gala", "Vim", "Prill", "Exo", "Grace", "Neelam", "Jaipur Brush"], ["Scrub Pad", "Steel Scrubber", "Sponge Scrub", "Kitchen Sponge", "Dish Brush", "Toilet Brush", "Floor Wiper", "Mop Refill", "Bathroom Brush", "Nylon Scrubber", "Scouring Pad", "Floor Brush Hard"], ["1 pc", "2 pcs", "3 pcs", "6 pcs"], cap=28)
_X += _g(SS, ["", "Patanjali", "Cycle Pure", "Zed Black", "Mangaldeep", "Hari Darshan", "Ambika", "Moksh", "Dhoop", "Cycle", "Shubh Kamna", "Aastha"], ["Agarbatti", "Sandal Agarbatti", "Rose Agarbatti", "Chandan Agarbatti", "Dhoop Sticks", "Dhoop Batti", "Camphor (Kapoor)", "Loban Dhoop Cones", "Sambrani Cups", "Havan Samagri", "Gangajal", "Ghee Diya Batti"], ["1 pack", "50 g", "100 g", "250 g"], cap=38)
_X += _g(SS, ["", "Home Choice", "Zip", "Tata", "Bag & Bin", "Garbage Max"], ["Garbage Bags Small", "Garbage Bags Medium", "Garbage Bags Large", "Aluminium Foil", "Cling Wrap", "Butter Paper", "Kitchen Tissue Roll", "Zip Lock Bags", "Disposable Plates", "Disposable Glasses", "Paper Napkins", "Toilet Paper Roll", "Face Tissue Box"], ["1 pack", "10 pcs", "30 pcs", "9 m", "30 m"], cap=22)
_X += _g(SS, ["Phenyle", "Dettol", "Savlon", "Lizol", "Cyclone", "Patanjali", "Domex"], ["Black Phenyl", "White Phenyl", "Disinfectant Liquid", "Naphthalene Balls", "Bleach", "Phenyl Concentrate"], ["250 ml", "500 ml", "1 L", "5 L", "100 g"], cap=16)
_X += _g(SS, ["", "Ship", "Cooking", "Tiger", "Swan", "Lotus", "Prestige"], ["Matchbox (Machis)", "Safety Matchbox", "Lighter", "Candle White", "Candle Colored", "Kerosene Wick", "Torch Cell", "Gas Lighter"], ["1 pc", "10 pcs", "6 pcs", "1 pack"], cap=16)

# ---------------- Personal care ----------------
_X += _g(PC, ["Lux", "Lifebuoy", "Dettol", "Dove", "Pears", "Santoor", "Cinthol", "Medimix", "Godrej No.1", "Fiama", "Nivea", "Hamam", "Margo", "Vivel", "Mysore Sandal", "Park Avenue", "Camay", "Liril", "Moti", "Patanjali", "Himalaya", "Savlon", "Rexona", "Dermicool", "Eva", "Johnson's", "Pond's", "Yardley", "Tata Fiama"],
         ["Soap", "Beauty Soap", "Bathing Bar", "Antiseptic Soap", "Moisturising Soap"], ["50 g", "75 g", "100 g", "125 g", "150 g", "Pack of 3", "Pack of 4"], cap=70)
_X += _g(PC, ["Dettol", "Lifebuoy", "Savlon", "Dove", "Palmolive", "Santoor", "Protex", "Medimix", "Patanjali", "Himalaya"], ["Hand Wash Liquid", "Hand Wash Refill", "Hand Sanitizer", "Body Wash", "Foaming Hand Wash"], ["50 ml", "200 ml", "250 ml", "500 ml", "750 ml"], cap=28)
_X += _g(PC, ["Colgate", "Pepsodent", "Dabur", "Close-Up", "Sensodyne", "Patanjali Dant Kanti", "Meswak", "Himalaya", "Oral-B", "Vicco", "Babool", "Dabur Red", "Aquafresh", "Parodontax", "Listerine"],
         ["Toothpaste", "Toothpaste Strong Teeth", "Toothpaste Fresh Gel", "Toothpaste Herbal", "Toothpaste Whitening", "Toothpaste Sensitive", "Toothpaste Cavity Protection"], ["50 g", "100 g", "150 g", "200 g", "300 g"], cap=48)
_X += _g(PC, ["Colgate", "Oral-B", "Pepsodent", "Dabur", "Sensodyne", "Close-Up", "Patanjali", "Listerine", "Aquafresh"], ["Toothbrush Soft", "Toothbrush Medium", "Toothbrush Zigzag", "Toothbrush Gum Care", "Toothbrush Kids", "Electric Toothbrush", "Mouthwash", "Tongue Cleaner", "Dental Floss"], ["1 pc", "2 pcs", "3 pcs", "250 ml"], cap=28)
_X += _g(PC, ["Clinic Plus", "Head & Shoulders", "Sunsilk", "Dove", "Pantene", "Tresemme", "L'Oreal Paris", "Himalaya", "Patanjali Kesh Kanti", "Chik", "Garnier", "Nyle", "Indulekha", "Vatika", "Meera", "Ayur", "Biotique", "Matrix", "Keratase", "Kesh King", "WOW", "Mamaearth", "Ogx", "Livon", "Bblunt", "Streax"],
         ["Shampoo", "Anti-Dandruff Shampoo", "Shampoo Anti Hairfall", "Shampoo Smooth & Silky", "Conditioner", "Shampoo + Conditioner", "Hair Serum", "Hair Mask", "Hair Gel", "Hair Cream", "Hair Colour Black", "Hair Colour Brown", "Hair Dye Natural Black"],
         ["6 ml", "80 ml", "180 ml", "340 ml", "650 ml"], cap=70)
_X += _g(PC, ["Parachute", "Dabur Amla", "Bajaj Almond Drops", "Navratna", "Vatika", "Indulekha", "Patanjali Kesh Kanti", "Kesh King", "Emami 7 Oils in One", "Himani Navratna", "Jasmine", "Nihar", "Shanti Amla", "Anmol Coconut", "Marico Nihar Naturals"],
         ["Hair Oil", "Coconut Hair Oil", "Amla Hair Oil", "Almond Hair Oil", "Cooling Hair Oil", "Jasmine Hair Oil", "Bhringraj Hair Oil", "Onion Hair Oil"], ["50 ml", "100 ml", "200 ml", "500 ml"], cap=38)
_X += _g(PC, ["Fair & Lovely", "Glow & Lovely", "Pond's", "Nivea", "Lakme", "Vaseline", "Himalaya", "Garnier", "Neutrogena", "Olay", "Boroline", "Patanjali", "Vicco Turmeric", "Joy", "Cetaphil", "Biotique", "Mamaearth", "Dermafique", "WOW", "Plum", "Lotus Herbals", "Dove", "Clean & Clear", "Everyuth", "Fiama"],
         ["Face Cream", "Face Wash", "Moisturiser", "Body Lotion", "Sunscreen SPF 30", "Sunscreen SPF 50", "Cold Cream", "Aloe Vera Gel", "Face Scrub", "Face Pack", "Lip Balm", "Petroleum Jelly", "Night Cream", "Day Cream", "Vitamin C Serum"], ["20 g", "50 g", "100 g", "200 ml", "400 ml"], cap=70)
_X += _g(PC, ["Fogg", "Axe", "Nivea", "Park Avenue", "Wild Stone", "Engage", "Set Wet", "Denver", "Layer'r", "Rexona", "Brut", "Old Spice", "Yardley", "Davidoff", "Adidas", "Playboy", "Villain", "Skinn", "Titan"],
         ["Deodorant Spray Men", "Deodorant Spray Women", "Perfume Spray", "Body Spray", "Roll-On", "Talcum Powder", "Aftershave Lotion", "Deo Stick"], ["50 ml", "120 ml", "150 ml", "200 ml", "100 g", "250 g"], cap=38)
_X += _g(PC, ["Gillette", "Super-Max", "Topaz", "Vilen", "Wilkinson", "Bic", "Schick", "Park Avenue", "7 O'Clock", "Godrej", "Ustra", "Cavin's"], ["Razor", "Razor Blades", "Shaving Cream", "Shaving Foam", "Shaving Gel", "Aftershave", "Disposable Razor", "Shaving Brush", "Trimmer Blade"], ["1 pc", "5 pcs", "10 pcs", "30 g", "70 g", "200 g"], cap=28)
_X += _g(PC, ["Whisper", "Stayfree", "Sofy", "Carefree", "Kotex", "Niine", "Pee Safe", "Sirona", "Everteen", "Paree", "Nua"], ["Sanitary Pads Regular", "Sanitary Pads XL", "Sanitary Pads Ultra", "Sanitary Pads Overnight", "Panty Liners", "Tampons", "Menstrual Cup"], ["6 pcs", "7 pcs", "15 pcs", "30 pcs", "40 pcs"], cap=22)
_X += _g(AN, ["Kissan", "Maggi", "Heinz", "Tops", "Veeba", "Del Monte", "Cremica", "Funfoods", "Ching's Secret", "Weikfield", "Dr. Oetker", "Smith & Jones", "Dabur Hommade", "Haldiram's", "Tasty Treat"],
         ["Tomato Ketchup", "Tomato Sauce", "Green Chilli Sauce", "Red Chilli Sauce", "Soya Sauce", "Schezwan Chutney", "Schezwan Sauce", "Vinegar", "Mayonnaise", "Pizza Pasta Sauce", "Mustard Sauce", "Peri Peri Sauce", "Chilli Garlic Sauce", "Thousand Island Dressing", "Tandoori Mayo", "Barbeque Sauce", "Hot Sauce", "Tamarind Chutney", "Mint Mayo", "Cheese Dip", "Sandwich Spread", "Pickle Masala"],
         ["100 g", "200 g", "500 g", "1 kg"], cap=50)
_X += _g(AN, ["Mother's Recipe", "Priya", "Ashoka", "Patanjali", "Aachi", "Nilon's", "Pachranga", "Bedekar", "Tata Sampann", "Mahashakti", "Cremica", "Rasoi Magic", "Mrs. Bector's", "Ruchi", "Zesty", "Grandma's"],
         ["Mixed Pickle", "Mango Pickle", "Lemon Pickle", "Green Chilli Pickle", "Garlic Pickle", "Amla Pickle", "Carrot Pickle", "Gunda Pickle", "Lime Pickle", "Ginger Pickle", "Tomato Pickle", "Chana Mango Pickle", "Aam Ka Achar", "Kerela Mango Pickle", "Brinjal Pickle", "Raw Mango Pickle", "Red Chilli Pickle", "Chicken Pickle", "Mix Veg Pickle", "Mango Chutney", "Pudina Chutney"],
         ["200 g", "400 g", "500 g", "1 kg"], cap=40)
_X += _g(AN, ["Kissan", "Dabur", "Patanjali", "Tops", "Del Monte", "Mala's", "Hershey's", "Nutella", "Sundrop", "Pintola", "Pro Nature", "Tata Sampann", "Mapro", "Nandini", "Sofit", "Epigamia", "Haldiram's", "Maiyas", "MTR", "Bagrry's", "Cadbury"],
         ["Mixed Fruit Jam", "Orange Marmalade", "Strawberry Jam", "Pineapple Jam", "Apple Jam", "Mango Jam", "Chocolate Spread", "Peanut Butter", "Honey", "Honey Squeezy", "Sugar-Free Jam", "Maple Syrup", "Agave Syrup", "Chocolate Syrup", "Date Syrup", "Hazelnut Spread"],
         ["100 g", "200 g", "350 g", "500 g", "1 kg"], cap=32)
_X += _g(AN, ["", "Tata Sampann", "Happilo", "Nutraj", "Vedaka", "Farmley", "Mohan", "Dabur", "Haldiram's", "Patanjali", "Hello Nature", "Rostaa", "Wonderland", "Mohan Dry Fruits", "Bhagwati"],
         ["Almonds (Badam)", "Cashew (Kaju)", "Cashew Broken", "Raisins (Kishmish)", "Raisins Black", "Pistachios (Pista)", "Pistachios Salted", "Walnuts (Akhrot)", "Walnut Kernels", "Dry Dates (Khajoor)", "Dates Seedless", "Figs (Anjeer)", "Apricot (Khubani)", "Prunes", "Cranberries", "Peanuts (Moongfali)", "Roasted Peanuts", "Salted Peanuts", "Makhana (Fox Nuts)", "Roasted Makhana", "Chironji (Charoli)", "Dry Coconut (Khopra)", "Dry Coconut Powder", "Watermelon Seeds", "Pumpkin Seeds", "Sunflower Seeds", "Flax Seeds", "Chia Seeds", "Mixed Dry Fruits", "Trail Mix", "Melon Seeds", "Cashew Roasted", "Almond Roasted", "Pine Nuts (Chilgoza)"],
         ["100 g", "250 g", "500 g", "1 kg"], cap=60)

_CUR_START = len(_X)
# ---------------- curated (nonsense combos se bachne ke liye haath se) ----------------
_X += _lines(PC, """
Dabur|Honitus Cough Syrup|50 ml,100 ml
Dabur|Chyawanprash|500 g,1 kg
Dabur|Honey|250 g,500 g,1 kg
Dabur|Hajmola Regular|120 g
Dabur|Pudin Hara|10 ml,30 ml
Dabur|Lal Tail Baby Massage Oil|100 ml,200 ml
Dabur|Gulabari Rose Water|250 ml
Patanjali|Honey|250 g,500 g
Patanjali|Aloe Vera Gel|150 ml,500 ml
Patanjali|Dant Kanti Toothpaste|100 g,200 g
Patanjali|Kesh Kanti Shampoo|180 ml
Patanjali|Saundarya Soap|75 g
Himalaya|Neem Face Wash|50 ml,100 ml,150 ml
Himalaya|Purifying Neem Scrub|100 ml
Himalaya|Nourishing Skin Cream|50 ml,100 ml
Himalaya|Baby Lotion|100 ml,200 ml
Himalaya|Baby Powder|100 g,200 g
Himalaya|Baby Soap|75 g
Vicks|VapoRub|5 ml,10 ml,25 ml,50 ml
Vicks|Inhaler|1 pc
Vicks|Action 500|10 tabs
Zandu|Balm|8 ml,25 ml
Zandu|Kesari Jivan|450 g
Amrutanjan|Pain Balm|9 ml,45 ml
Moov|Pain Relief Cream|15 g,50 g
Moov|Spray|50 g
Iodex|Pain Balm|8 g,40 g
Volini|Pain Relief Gel|15 g,30 g
Volini|Pain Relief Spray|40 g,100 g
Boroline|Antiseptic Cream|20 g,40 g
Burnol|Cream|20 g
Savlon|Antiseptic Liquid|60 ml,200 ml,500 ml
Dettol|Antiseptic Liquid|60 ml,125 ml,250 ml,550 ml,1 L
Dettol|Original Soap|75 g,125 g
Dettol|Cool Soap|75 g,125 g
Dettol|Hand Sanitizer|50 ml,200 ml
Eno|Fruit Salt Regular|5 g,100 g
Eno|Fruit Salt Lemon|5 g,100 g
Digene|Antacid Tablets|15 tabs
Gelusil|MPS Tablets|10 tabs
Crocin|Advance|15 tabs
Dolo|650|15 tabs
Strepsils|Orange Lozenges|8 pcs
Strepsils|Honey Lemon|8 pcs
Band-Aid|Flexible Fabric|10 pcs,20 pcs
Johnson's|Baby Powder|50 g,100 g,200 g,400 g
Johnson's|Baby Lotion|100 ml,200 ml,500 ml
Johnson's|Baby Oil|100 ml,200 ml
Johnson's|Baby Shampoo|100 ml,200 ml
Johnson's|Baby Soap|50 g,100 g
Johnson's|Baby Wipes|20 pcs,72 pcs
Pampers|Diapers Pants Small|20 pcs,42 pcs
Pampers|Diapers Pants Medium|18 pcs,38 pcs
Pampers|Diapers Pants Large|16 pcs,34 pcs
Pampers|Diapers Pants XL|14 pcs,30 pcs
Huggies|Wonder Pants Medium|20 pcs,52 pcs
Huggies|Wonder Pants Large|18 pcs,44 pcs
MamyPoko|Pants Standard Medium|18 pcs,56 pcs
MamyPoko|Pants Standard Large|18 pcs,50 pcs
Cerelac|Wheat Apple|300 g
Cerelac|Rice|300 g
Cerelac|Mixed Fruit|300 g
Nestle|Lactogen 1|400 g
Nestle|Lactogen 2|400 g
Nestle|Nan Pro 1|400 g
Nestle|Nan Pro 2|400 g
Farex|Baby Cereal|300 g
Cotton|Cotton Buds|100 pcs,200 pcs
Cotton|Cotton Roll|50 g,100 g,500 g
Wet Ones|Wet Wipes|20 pcs,40 pcs
Lakme|Kajal|1 pc
Lakme|Compact Powder|9 g
Lakme|Lipstick|1 pc
Maybelline|Colossal Kajal|1 pc
Maybelline|Lipstick|1 pc
Revlon|Nail Polish|1 pc
Streax|Hair Colour Black|1 pack
Garnier|Colour Naturals Black|1 pack
Godrej|Expert Rich Creme Black|1 pack
Revlon|ColorSilk Hair Color|1 pack
Henna|Mehendi Powder|100 g,200 g
Comb|Plastic Comb|1 pc
Nail Cutter|Nail Cutter|1 pc
Pee Safe|Toilet Seat Sanitizer|1 pc
Pee Safe|Wet Wipes|10 pcs
Bindi|Bindi Packet|1 pack
Sindoor|Sindoor|1 pc
""")
_X += _lines(AN, """
MTR|Ready to Eat Dal Makhani|300 g
MTR|Ready to Eat Paneer Butter Masala|300 g
MTR|Ready to Eat Rajma Masala|300 g
MTR|Ready to Eat Pav Bhaji|300 g
MTR|Rava Idli Mix|200 g,500 g
MTR|Instant Dosa Mix|200 g,500 g
MTR|Upma Mix|200 g
MTR|Poha Mix|180 g
MTR|Gulab Jamun Mix|180 g,500 g
MTR|Sambar Powder|100 g,200 g
MTR|Rasam Powder|100 g
MTR|Vermicelli|180 g
Haldiram's|Ready to Eat Dal Makhani|300 g
Haldiram's|Ready to Eat Paneer Butter Masala|300 g
Haldiram's|Ready to Eat Pav Bhaji|300 g
Haldiram's|Instant Poha|80 g
Haldiram's|Instant Upma|80 g
Gits|Gulab Jamun Mix|100 g,500 g
Gits|Dhokla Mix|200 g
Gits|Idli Mix|200 g
Gits|Dosa Mix|200 g
Gits|Rasmalai Mix|100 g
Gits|Kheer Mix|100 g
Knorr|Tomato Soup|45 g
Knorr|Sweet Corn Soup|44 g
Knorr|Hot & Sour Veg Soup|43 g
Ching's Secret|Schezwan Fried Rice Masala|20 g
Ching's Secret|Hakka Noodles|150 g
Ching's Secret|Schezwan Chutney|250 g
Ching's Secret|Dark Soy Sauce|200 g
Ching's Secret|Green Chilli Sauce|190 g
Ching's Secret|Red Chilli Sauce|190 g
Weikfield|Baking Powder|100 g
Weikfield|Baking Soda|100 g
Weikfield|Custard Powder Vanilla|100 g,300 g
Weikfield|Cornflour|100 g,500 g
Weikfield|Cocoa Powder|50 g
Dr. Oetker|Vanilla Essence|20 ml
Dr. Oetker|Mayonnaise|250 g
Dr. Oetker|Cake Mix Chocolate|250 g
Borges|Penne Pasta|500 g
Borges|Spaghetti|500 g
Del Monte|Penne Pasta|500 g
Del Monte|Spaghetti|500 g
Bambino|Vermicelli|400 g
Bambino|Macaroni|400 g
Bambino|Spaghetti|400 g
Wai Wai|Instant Noodles Chicken|75 g
Wai Wai|Instant Noodles Veg|75 g
Top Ramen|Curry Noodles|70 g
Top Ramen|Masala Noodles|70 g
Cornitos|Nacho Crispy Cheese|60 g,150 g
Tata|Salt Lite|1 kg
Tata|Soulfull Ragi Bites|250 g
Tata|Soulfull Masala Oats|500 g
Eveready|AA Battery Heavy Duty|4 pcs,10 pcs
Eveready|AAA Battery|4 pcs
Eveready|LED Torch|1 pc
Duracell|AA Alkaline Battery|2 pcs,4 pcs
Duracell|AAA Alkaline Battery|2 pcs,4 pcs
Duracell|9V Battery|1 pc
Panasonic|AA Battery|4 pcs
Panasonic|Button Cell CR2032|1 pc
Philips|LED Bulb 9W|1 pc
Philips|LED Bulb 12W|1 pc
Philips|LED Bulb 5W|1 pc
Philips|LED Tube Light 20W|1 pc
Syska|LED Bulb 9W|1 pc
Syska|LED Bulb 12W|1 pc
Syska|Power Bank|1 pc
Wipro|LED Bulb 9W|1 pc
Crompton|LED Bulb 9W|1 pc
Havells|Switch 6A|1 pc
Anchor|Extension Board 4 Socket|1 pc
Milton|Water Bottle|500 ml,750 ml,1 L
Milton|Thermosteel Flask|500 ml,1 L
Milton|Lunch Box|1 pc
Cello|Water Bottle|1 L
Cello|Plastic Bucket|16 L
Cello|Water Jug|1.5 L
Prestige|Pressure Cooker|2 L,3 L,5 L
Hawkins|Pressure Cooker|2 L,3 L,5 L
Pigeon|Non-stick Tawa|1 pc
Classmate|Notebook Single Line 180 pages|1 pc
Classmate|Notebook Single Line 120 pages|1 pc
Classmate|Notebook Four Line|1 pc
Classmate|Notebook Square|1 pc
Classmate|Notebook Unruled|1 pc
Classmate|Drawing Book|1 pc
Classmate|Long Notebook|1 pc
Navneet|Register|1 pc
Camlin|Geometry Box|1 pc
Camlin|Pencil HB|10 pcs
Camlin|Colour Pencils 12 shades|1 pack
Camlin|Sketch Pens 12 shades|1 pack
Camlin|Oil Pastels 12 shades|1 pack
Camlin|Fevicryl Glue|30 ml
Reynolds|Ball Pen Blue 045|1 pc,10 pcs
Reynolds|Ball Pen Black 045|1 pc,10 pcs
Reynolds|Trimax Ball Pen|1 pc,10 pcs
Reynolds|Jiffy Ball Pen|1 pc,10 pcs
Cello|Butterflow Ball Pen Blue|1 pc,10 pcs
Cello|Gripper Ball Pen|1 pc,10 pcs
Linc|Pentonic Ball Pen Blue|1 pc,10 pcs
Pilot|V5 Pen|1 pc
Parker|Quink Ink Blue|1 pc
Natraj|Pencil HB|10 pcs
Natraj|Eraser|1 pc
Natraj|Sharpener|1 pc
Apsara|Platinum Pencil|10 pcs
Apsara|Eraser|1 pc
Doms|Pencil HB|10 pcs
Doms|Geometry Box|1 pc
Doms|Colour Pencils 12 shades|1 pack
Kangaro|Stapler|1 pc
Kangaro|Staple Pins|1 pack
Fevicol|MR|50 g,100 g,200 g
Fevikwik|Super Glue|1 g,3 g
Pidilite|Fevistik Glue Stick|8 g,15 g
Scotch|Cello Tape|1 pc
Post-it|Sticky Notes|1 pack
JK|Copier Paper A4|1 pack
Paper Plate|Disposable Plates|25 pcs,50 pcs
Paper Cup|Disposable Cups|25 pcs,50 pcs
Napkin|Paper Napkin|50 pcs,100 pcs
Tissue|Tissue Box|100 pulls,200 pulls
Tissue|Toilet Roll|1 pc,4 pcs
""")
_X += _lines(MS, """
Everest|Tikhalal Chilli Powder|50 g,100 g,200 g
Everest|Shahi Paneer Masala|50 g,100 g
Everest|Pani Puri Masala|50 g
Everest|Chicken Masala|50 g,100 g
Everest|Sambhar Masala|100 g,200 g
MDH|Chunky Chat Masala|100 g
MDH|Deggi Mirch|100 g,500 g
MDH|Haldi Powder|100 g,200 g,500 g
Catch|Sprinklers Black Salt|100 g
Catch|Sprinklers Chaat Masala|40 g
Catch|Mixed Herbs|10 g
Catch|Oregano|10 g
Catch|Chilli Flakes|10 g
Eastern|Chicken Masala|100 g
Eastern|Sambar Powder|100 g,250 g
Eastern|Fish Curry Masala|100 g
Aachi|Chicken Masala|50 g,200 g
Aachi|Sambar Powder|50 g,200 g
Aachi|Rasam Powder|50 g
""")

# ---------------- dedupe + stable barcode ----------------

_X += _lines(AD, """
|Toor Dal|250 g,500 g,1 kg
|Arhar Dal|250 g,500 g,1 kg
|Moong Dal|250 g,500 g,1 kg
|Moong Dal Chilka|250 g,500 g,1 kg
|Moong Whole (Sabut Moong)|250 g,500 g,1 kg
|Masoor Dal|250 g,500 g,1 kg
|Masoor Whole|250 g,500 g,1 kg
|Chana Dal|250 g,500 g,1 kg
|Kala Chana|250 g,500 g,1 kg
|Kabuli Chana (Chole)|250 g,500 g,1 kg
|Desi Chana|250 g,500 g,1 kg
|Urad Dal|250 g,500 g,1 kg
|Urad Dal Chilka|250 g,500 g,1 kg
|Urad Whole (Kali Dal)|250 g,500 g,1 kg
|Rajma Red|250 g,500 g,1 kg
|Rajma Chitra|250 g,500 g,1 kg
|Lobia (Black Eyed Peas)|250 g,500 g,1 kg
|Matar Dal|250 g,500 g,1 kg
|Matar Dry White|250 g,500 g,1 kg
|Matar Dry Green|250 g,500 g,1 kg
|Horse Gram (Kulthi)|250 g,500 g,1 kg
|Soya Chunks|250 g,500 g,1 kg
|Besan|250 g,500 g,1 kg
|Sattu|250 g,500 g,1 kg
""")
_X += _lines(AD, """
|Sona Masoori Rice|500 g,1 kg,5 kg
|Basmati Rice|500 g,1 kg,5 kg
|Basmati Rice Premium|500 g,1 kg,5 kg
|Basmati Rice Tibar|500 g,1 kg,5 kg
|Parmal Rice|500 g,1 kg,5 kg
|Sela Rice (Parboiled)|500 g,1 kg,5 kg
|Kolam Rice|500 g,1 kg,5 kg
|Ponni Rice|500 g,1 kg,5 kg
|Gobindobhog Rice|500 g,1 kg,5 kg
|Brown Rice|500 g,1 kg,5 kg
|Red Rice|500 g,1 kg,5 kg
|Black Rice|500 g,1 kg,5 kg
|Rice Broken (Tukda)|500 g,1 kg,5 kg
|Idli Rice|500 g,1 kg,5 kg
|Poha Thick|500 g,1 kg,5 kg
|Poha Thin|500 g,1 kg,5 kg
|Murmura (Puffed Rice)|500 g,1 kg,5 kg
|Sabudana|500 g,1 kg,5 kg
|Sabudana Medium|500 g,1 kg,5 kg
|Daliya|500 g,1 kg,5 kg
|Sooji (Rava)|500 g,1 kg,5 kg
|Rice Flour|500 g,1 kg,5 kg
|Singhara Atta|500 g,1 kg,5 kg
|Kuttu Atta|500 g,1 kg,5 kg
|Makki Atta|500 g,1 kg,5 kg
|Ragi Atta|500 g,1 kg,5 kg
|Bajra Atta|500 g,1 kg,5 kg
|Jowar Atta|500 g,1 kg,5 kg
|Multigrain Atta|500 g,1 kg,5 kg
|Atta Loose Chakki|500 g,1 kg,5 kg
|Maida Loose|500 g,1 kg,5 kg
|Besan Loose|500 g,1 kg,5 kg
""")
_X += _lines(MS, """
|Haldi Powder|100 g,250 g,500 g
|Haldi Whole|100 g,250 g,500 g
|Lal Mirch Powder|100 g,250 g,500 g
|Lal Mirch Whole|100 g,250 g,500 g
|Dhaniya Powder|100 g,250 g,500 g
|Dhaniya Whole|100 g,250 g,500 g
|Jeera Whole|100 g,250 g,500 g
|Jeera Powder|100 g,250 g,500 g
|Sarson (Mustard Seeds)|100 g,250 g,500 g
|Methi Dana|100 g,250 g,500 g
|Saunf|100 g,250 g,500 g
|Ajwain|100 g,250 g,500 g
|Kali Mirch Whole|100 g,250 g,500 g
|Kali Mirch Powder|100 g,250 g,500 g
|Elaichi Green|100 g,250 g,500 g
|Elaichi Black|100 g,250 g,500 g
|Laung (Clove)|100 g,250 g,500 g
|Dalchini (Cinnamon)|100 g,250 g,500 g
|Tej Patta|100 g,250 g,500 g
|Hing|100 g,250 g,500 g
|Imli (Tamarind)|100 g,250 g,500 g
|Kasuri Methi|100 g,250 g,500 g
|Amchur Powder|100 g,250 g,500 g
|Jaiphal|100 g,250 g,500 g
|Javitri|100 g,250 g,500 g
|Shahi Jeera|100 g,250 g,500 g
|Khus Khus (Poppy Seeds)|100 g,250 g,500 g
|Til White|100 g,250 g,500 g
|Til Black|100 g,250 g,500 g
|Sendha Namak (Rock Salt)|100 g,250 g,500 g
|Kala Namak|100 g,250 g,500 g
|Namak Loose|100 g,250 g,500 g
|Sugar Loose|100 g,250 g,500 g
|Sugar Small Grain|100 g,250 g,500 g
|Mishri|100 g,250 g,500 g
|Gud (Jaggery)|100 g,250 g,500 g
|Gud Powder|100 g,250 g,500 g
|Boora (Bura Sugar)|100 g,250 g,500 g
|Cheeni Loose|100 g,250 g,500 g
""")
_X += _lines(AN, """
|Kaju (Cashew)|100 g,250 g,500 g,1 kg
|Badam (Almond)|100 g,250 g,500 g,1 kg
|Kishmish (Raisins)|100 g,250 g,500 g,1 kg
|Akhrot (Walnut)|100 g,250 g,500 g,1 kg
|Pista|100 g,250 g,500 g,1 kg
|Anjeer (Fig)|100 g,250 g,500 g,1 kg
|Khajur (Dates)|100 g,250 g,500 g,1 kg
|Chhuara (Dry Dates)|100 g,250 g,500 g,1 kg
|Makhana (Fox Nut)|100 g,250 g,500 g,1 kg
|Moongfali (Peanut)|100 g,250 g,500 g,1 kg
|Moongfali Roasted|100 g,250 g,500 g,1 kg
|Chironji|100 g,250 g,500 g,1 kg
|Dry Coconut (Khopra)|100 g,250 g,500 g,1 kg
|Narial Gola|100 g,250 g,500 g,1 kg
|Munakka|100 g,250 g,500 g,1 kg
|Mixed Dry Fruits|100 g,250 g,500 g,1 kg
|Chana Roasted (Bhuna Chana)|100 g,250 g,500 g,1 kg
|Chana Sattu Roasted|100 g,250 g,500 g,1 kg
|Rewdi|100 g,250 g,500 g,1 kg
|Gajak|100 g,250 g,500 g,1 kg
|Chikki|100 g,250 g,500 g,1 kg
""")


TARGET = 2900


def _build():
    seen = {(r[1].lower(), (r[2] or "").lower(), r[3].lower()) for r in _OLD_ROWS}
    out = list(_OLD_ROWS)
    gen, cur = _X[:_CUR_START], _X[_CUR_START:]
    room = TARGET - len(_OLD_ROWS) - len(cur)
    if len(gen) > room:  # deterministic, category-balanced downsample
        gen = sorted(gen, key=lambda r: _h.sha1(("|".join(r)).encode()).hexdigest())
        by = {}
        for r in gen:
            by.setdefault(r[0], []).append(r)
        tot = len(gen)
        keep = []
        for c, lst in by.items():
            keep += lst[: max(40, int(room * len(lst) / tot))]
        gen = keep
    for cat, brand, name, unit in gen + cur:
        k = (name.lower(), (brand or "").lower(), unit.lower())
        if k in seen:
            continue
        seen.add(k)
        code = "SG" + _h.sha1("|".join(k).encode()).hexdigest()[:10].upper()
        out.append((code, name, (brand or None), unit, cat, 0))
    return out


ROWS = _build()
