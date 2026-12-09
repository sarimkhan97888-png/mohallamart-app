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

ROWS = []
for _i, _l in enumerate(_ROWS, start=1):
    cat, brand, name, unit, mrp = _l.split("|")
    ROWS.append(("SD%04d" % _i, name.strip(), (brand.strip() or None), unit.strip(), cat.strip(), 0))   # MRP/price dukaan khud rakhti hai (har dukaan ka alag)
