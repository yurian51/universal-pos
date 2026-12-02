package space.altavox.domain.model

data class BusinessCategoryChoice(val value: String, val swahili: String)

object BusinessCategoryCatalog {
    val choices = listOf(
        BusinessCategoryChoice("Accounting & Auditing", "Uhasibu na ukaguzi"),
        BusinessCategoryChoice("Interior Design", "Ubunifu wa ndani"),
        BusinessCategoryChoice("Automobiles & Auto Parts", "Magari na vipuri"),
        BusinessCategoryChoice("Salon & Spa", "Saluni na spa"),
        BusinessCategoryChoice("Liquor Store", "Duka la vinywaji"),
        BusinessCategoryChoice("Books & Stationery", "Vitabu na vifaa vya ofisi"),
        BusinessCategoryChoice("Construction Materials & Equipment", "Vifaa vya ujenzi"),
        BusinessCategoryChoice("Repairs, Plumbing & Electrical Services", "Matengenezo, mabomba na umeme"),
        BusinessCategoryChoice("Chemicals & Fertilizers", "Kemikali na mbolea"),
        BusinessCategoryChoice("Computer Equipment & Software", "Kompyuta na programu"),
        BusinessCategoryChoice("Electrical & Electronic Equipment", "Vifaa vya umeme na elektroniki"),
        BusinessCategoryChoice("Fashion Accessories & Cosmetics", "Mapambo na vipodozi"),
        BusinessCategoryChoice("Tailoring & Boutique", "Ushonaji na boutique"),
        BusinessCategoryChoice("Fruit & Vegetables", "Matunda na mboga"),
        BusinessCategoryChoice("General Merchant", "Duka la jumla na rejareja"),
        BusinessCategoryChoice("FMCG Products", "Bidhaa za matumizi ya kila siku"),
        BusinessCategoryChoice("Dairy & Poultry", "Maziwa na ufugaji wa kuku"),
        BusinessCategoryChoice("Furniture", "Samani"),
        BusinessCategoryChoice("Garments & Fashion", "Nguo na mitindo"),
        BusinessCategoryChoice("Jewellery & Gems", "Vito na madini ya thamani"),
        BusinessCategoryChoice("Pharmacy & Medical", "Duka la dawa na vifaa tiba"),
        BusinessCategoryChoice("Hardware Store", "Duka la vifaa vya ujenzi"),
        BusinessCategoryChoice("Industrial Machinery & Equipment", "Mitambo na vifaa vya viwanda"),
        BusinessCategoryChoice("Mobile Phones & Accessories", "Simu na vifaa vyake"),
        BusinessCategoryChoice("Nursery & Plants", "Vitalu na mimea"),
        BusinessCategoryChoice("Petrol Stations & Petroleum", "Vituo vya mafuta"),
        BusinessCategoryChoice("Restaurant & Hotel", "Migahawa na hoteli"),
        BusinessCategoryChoice("Footwear", "Viatu"),
        BusinessCategoryChoice("Paper & Paper Products", "Karatasi na bidhaa zake"),
        BusinessCategoryChoice("Bakery & Sweets", "Mikate na vitafunwa"),
        BusinessCategoryChoice("Gifts & Toys", "Zawadi na vinyago"),
        BusinessCategoryChoice("Laundry & Dry Cleaning", "Kufua na kusafisha nguo"),
        BusinessCategoryChoice("Coaching & Training", "Mafunzo na ufundishaji"),
        BusinessCategoryChoice("Renting & Leasing", "Ukodishaji"),
        BusinessCategoryChoice("Fitness Center", "Mazoezi na afya"),
        BusinessCategoryChoice("Oil & Gas", "Mafuta na gesi"),
        BusinessCategoryChoice("Real Estate", "Mali isiyohamishika"),
        BusinessCategoryChoice("NGO & Charity", "Asasi na misaada"),
        BusinessCategoryChoice("Tours & Travel", "Utalii na safari"),
        BusinessCategoryChoice("Agriculture & Farm Produce", "Kilimo na mazao"),
        BusinessCategoryChoice("Agrovet & Animal Feed", "Pembejeo na chakula cha mifugo"),
        BusinessCategoryChoice("Livestock & Veterinary Services", "Mifugo na huduma za mifugo"),
        BusinessCategoryChoice("Fishing & Seafood", "Uvuvi na vyakula vya baharini"),
        BusinessCategoryChoice("Grain Milling & Food Processing", "Kusaga nafaka na kusindika chakula"),
        BusinessCategoryChoice("Butchery", "Bucha"),
        BusinessCategoryChoice("Food Vending & Catering", "Mama lishe na upishi"),
        BusinessCategoryChoice("Kiosk & Convenience Shop", "Kibanda na duka dogo"),
        BusinessCategoryChoice("Mobile Money Agency", "Wakala wa pesa kwa simu"),
        BusinessCategoryChoice("Banking Agency", "Wakala wa benki"),
        BusinessCategoryChoice("Transport & Logistics", "Usafirishaji na usambazaji"),
        BusinessCategoryChoice("Motorcycle Taxi & Delivery", "Bodaboda na usafirishaji"),
        BusinessCategoryChoice("Vehicle Repair & Garage", "Gereji na matengenezo ya magari"),
        BusinessCategoryChoice("Car Wash", "Kuosha magari"),
        BusinessCategoryChoice("Printing & Photocopying", "Uchapishaji na fotokopi"),
        BusinessCategoryChoice("Photography & Media", "Picha na vyombo vya habari"),
        BusinessCategoryChoice("Internet Cafe & Digital Services", "Internet cafe na huduma za kidijitali"),
        BusinessCategoryChoice("Solar & Renewable Energy", "Nishati ya jua na jadidifu"),
        BusinessCategoryChoice("Water Supply & Purification", "Maji na usafishaji"),
        BusinessCategoryChoice("Building & Construction Services", "Ujenzi na ukandarasi"),
        BusinessCategoryChoice("Mining & Quarrying", "Uchimbaji na machimbo"),
        BusinessCategoryChoice("Crafts & Handicrafts", "Sanaa na kazi za mikono"),
        BusinessCategoryChoice("Education & Schools", "Elimu na shule"),
        BusinessCategoryChoice("Health Clinic & Laboratory", "Kliniki na maabara"),
        BusinessCategoryChoice("Events & Entertainment", "Matukio na burudani"),
        BusinessCategoryChoice("Cleaning & Sanitation", "Usafi na taka"),
        BusinessCategoryChoice("Manufacturing & Workshops", "Uzalishaji na karakana"),
        BusinessCategoryChoice("Professional & Consulting Services", "Huduma za kitaalamu na ushauri"),
        BusinessCategoryChoice("Other", "Nyingine")
    )

    fun search(query: String): List<BusinessCategoryChoice> {
        val term = query.trim()
        return if (term.isEmpty()) choices else choices.filter {
            it.value.contains(term, ignoreCase = true) || it.swahili.contains(term, ignoreCase = true)
        }
    }
}
