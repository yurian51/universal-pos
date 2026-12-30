package space.altavox.domain.model

/** A suggested, editable service item for a business industry profile. */
data class BusinessServicePreset(
    val name: String,
    val category: String,
    val unit: String,
    val description: String,
    /** Suggested unit selling rate in TZS; null means the merchant must set it. */
    val defaultSellingPriceTzs: Long? = null
)

/** Default service offerings that businesses can tailor to their actual operation. */
object BusinessServiceCatalog {
    private val presetsByProfile: Map<IndustryProfile, List<BusinessServicePreset>> = mapOf(
        IndustryProfile.RETAIL to listOf(
            preset("Gift Wrapping", "Customer Services", "Item", "Wrap purchases for gifts and special occasions"),
            preset("Retail Product Delivery", "Delivery", "Delivery", "Deliver purchased items to the customer"),
            preset("Product Assembly", "Installation", "Item", "Assemble eligible products for the customer"),
            preset("Product Setup", "Customer Services", "Session", "Help customers set up or use purchased products")
        ),
        IndustryProfile.SUPERMARKET to listOf(
            preset("Grocery Delivery", "Delivery", "Delivery", "Deliver packed grocery orders to customers"),
            preset("Meat Cutting & Packing", "Food Preparation", "Kg", "Cut and pack meat to customer specifications"),
            preset("Bulk Grocery Packing", "Order Preparation", "Order", "Prepare and pack bulk household shopping orders"),
            preset("Fresh Produce Preparation", "Food Preparation", "Kg", "Wash, trim, or pack fresh produce on request")
        ),
        IndustryProfile.WHOLESALE to listOf(
            preset("Wholesale Order Picking", "Order Fulfilment", "Order", "Pick and consolidate goods for bulk orders"),
            preset("Wholesale Delivery", "Delivery", "Delivery", "Deliver bulk orders to business customers"),
            preset("Bulk Repacking", "Packaging", "Carton", "Repack goods into customer-requested quantities"),
            preset("Sourcing & Procurement", "Procurement", "Job", "Source products requested by business customers")
        ),
        IndustryProfile.RESTAURANT to listOf(
            preset("Restaurant Catering", "Catering", "Event", "Prepare and serve food for off-site events"),
            preset("Takeaway Order Preparation", "Food Service", "Order", "Prepare customer orders for takeaway collection"),
            preset("Restaurant Delivery", "Delivery", "Delivery", "Deliver prepared meals to customers"),
            preset("Private Dining & Events", "Events", "Event", "Host private dining or small business events")
        ),
        IndustryProfile.HOSPITALITY to listOf(
            preset("Room Service", "Guest Services", "Visit", "Deliver food or requested items to guest rooms"),
            preset("Banquet & Event Hosting", "Events", "Event", "Provide venue and hospitality services for events"),
            preset("Guest Laundry", "Laundry", "Load", "Wash and return guest laundry"),
            preset("Airport Transfer", "Transport", "Trip", "Arrange scheduled guest transport")
        ),
        IndustryProfile.PHARMACY to listOf(
            preset("Prescription Dispensing", "Pharmacy Services", "Prescription", "Prepare and dispense prescriptions under qualified pharmacy supervision"),
            preset("Medicine Delivery", "Delivery", "Delivery", "Deliver eligible medicines to customers"),
            preset("Blood Pressure Screening", "Wellness Screening", "Visit", "Record a basic blood pressure screening by qualified staff"),
            preset("Medicine Refill Support", "Patient Support", "Visit", "Help customers manage and request repeat prescriptions")
        ),
        IndustryProfile.HEALTHCARE to listOf(
            preset("Patient Consultation", "Clinical Services", "Visit", "Record a consultation delivered by a qualified clinician"),
            preset("Appointment Booking", "Patient Services", "Appointment", "Schedule or manage a patient appointment"),
            preset("Laboratory Test", "Laboratory Services", "Test", "Record an available laboratory test performed by qualified staff"),
            preset("Patient Follow-up", "Patient Services", "Visit", "Schedule and record a clinical follow-up visit")
        ),
        IndustryProfile.HARDWARE to listOf(
            preset("Timber Cutting to Size", "Cutting Services", "Cut", "Cut timber to customer-provided measurements"),
            preset("Glass Cutting to Size", "Cutting Services", "Cut", "Cut glass to customer-provided measurements"),
            preset("Paint Tinting", "Product Customisation", "Litre", "Tint paint to a selected colour"),
            preset("Hardware Delivery", "Delivery", "Delivery", "Deliver building materials to the customer site"),
            preset("Fixture Installation", "Installation", "Job", "Install eligible fixtures and hardware")
        ),
        IndustryProfile.FASHION to listOf(
            preset("Clothing Alterations", "Tailoring", "Item", "Adjust garment fit, hems, or sizing"),
            preset("Custom Tailoring", "Tailoring", "Garment", "Make a garment to customer measurements"),
            preset("Garment Repairs", "Repairs", "Item", "Repair seams, zips, buttons, or other garment details"),
            preset("Made-to-Measure Fitting", "Tailoring", "Session", "Take measurements and fit a custom garment")
        ),
        IndustryProfile.ELECTRONICS to listOf(
            preset("Device Diagnostics", "Repair & Support", "Device", "Inspect a device and provide a repair estimate"),
            preset("Device Repair", "Repair & Support", "Device", "Repair eligible electronic devices"),
            preset("Device Setup & Data Transfer", "Installation", "Device", "Set up a device and transfer customer-approved data"),
            preset("Electronics Installation", "Installation", "Job", "Install eligible electronics at the customer site"),
            preset("Warranty Inspection", "Warranty", "Device", "Inspect a device for a warranty claim")
        ),
        IndustryProfile.MANUFACTURING to listOf(
            preset("Custom Production Run", "Contract Manufacturing", "Batch", "Produce an agreed batch to customer specifications"),
            preset("Product Finishing", "Production Services", "Batch", "Finish, label, or prepare customer goods"),
            preset("Contract Packaging", "Packaging", "Batch", "Pack finished goods to customer requirements"),
            preset("Production Consultation", "Technical Services", "Session", "Review production requirements and specifications")
        ),
        IndustryProfile.DISTRIBUTION to listOf(
            preset("Scheduled Business Delivery", "Delivery", "Delivery", "Deliver customer orders on an agreed route and date"),
            preset("Order Consolidation", "Order Fulfilment", "Order", "Combine products from multiple orders for dispatch"),
            preset("Field Sales Visit", "Field Sales", "Visit", "Record an in-person customer sales or account visit"),
            preset("Customer Stock Replenishment", "Replenishment", "Visit", "Review and replenish an agreed customer order")
        ),
        IndustryProfile.LOGISTICS to listOf(
            preset("Short-term Warehousing", "Warehousing", "Pallet-Day", "Store customer goods for an agreed period"),
            preset("Pick, Pack & Dispatch", "Fulfilment", "Order", "Pick, pack, and prepare an order for dispatch"),
            preset("Freight Coordination", "Transport", "Shipment", "Coordinate a customer shipment with a carrier"),
            preset("Last-mile Delivery", "Delivery", "Delivery", "Deliver consignments to their final destination")
        ),
        IndustryProfile.STATIONERY to listOf(
            preset("Stationery Gift Wrapping", "Retail Services", "Item", "Wrap stationery or book purchases"),
            preset("School Supply Bundling", "School Services", "Set", "Bundle school supplies from a requested list"),
            preset("Book Covering", "Book Services", "Book", "Cover or label customer books"),
            preset("Stationery Delivery", "Delivery", "Delivery", "Deliver stationery orders to schools or offices"),
            preset("School Term Supply Kit Assembly", "School Services", "Set", "Assemble custom textbook, exercise book, and geometry kits per term list"),
            preset("Corporate Monthly Stationery Retainer", "Office Retainers", "Month", "Scheduled monthly office stationery and paper ream replenishment"),
            preset("Custom Rubber Seal & Stamp Engraving", "Card & Stamp Services", "Piece", "Engrave company seals, date stamps, and self-inking signatures"),
            preset("Lanyard, Badge & Event Pass Finishing", "Event Printing", "Set", "Produce branded lanyards, conference badges, and laminated passes"),
            preset("Thermal Mug & Corporate Merchandise Print", "Promotional Printing", "Piece", "Sublimation printing on corporate mugs, notebooks, and pens")
        ),
        IndustryProfile.STATIONERY_AND_SERVICES to listOf(
            preset("Document Scanning", "Digital Services", "Page", "Scan customer documents into digital files"),
            preset("Photocopying", "Copying & Printing", "Copy", "Make document photocopies to customer specifications"),
            preset("Typing (per page)", "Typing & Documentation", "Page", "Type customer-provided text, forms, letters, reports, or assignments; default rate TZS 500 per page", 500L),
            preset("Printing (per page)", "Copying & Printing", "Page", "Print customer-ready documents; default rate TZS 500 per printed page", 500L),
            preset("Typing + Printing (per page)", "Typing & Printing", "Page", "Combined service: TZS 500 typing + TZS 500 printing = TZS 1,000 per page; quantity is charged per page", 1000L),
            preset("Black & White Printing", "Copying & Printing", "Page", "Monochrome print from customer files"),
            preset("Colour Printing", "Copying & Printing", "Page", "Colour print from customer files"),
            preset("Document Editing & Formatting", "Typing & Documentation", "Document", "Proofread, format, paginate, and standardize customer documents"),
            preset("CV & Resume Preparation", "Typing & Documentation", "Document", "Prepare and format professional CVs and resumes"),
            preset("Letter & Application Writing", "Typing & Documentation", "Document", "Type and format letters and applications from customer-provided content"),
            preset("Email & Online Submission Assistance", "Digital Services", "Submission", "Assist customer with email, file attachment, and online submission"),
            preset("Internet & Computer Use", "Computer Services", "Hour", "Time-based access to workstation and internet; rate configured by merchant"),
            preset("PDF Conversion & Compression", "Digital Services", "Document", "Convert, merge, split, or compress customer PDFs"),
            preset("Document Photo Capture", "Digital Services", "Page", "Capture paper documents to image or PDF"),
            preset("Lamination", "Finishing", "Piece", "Lamination by selected paper or ID size"),
            preset("Spiral / Comb Binding", "Finishing", "Book", "Spiral, wire-o, or comb binding by thickness"),
            preset("Stapling & Booklet Finishing", "Finishing", "Book", "Fold, staple, and finish booklets"),
            preset("Rubber Stamp & Seal", "Card & Stamp Services", "Piece", "Custom stamp/seal order and engraving"),
            preset("Graphic Design & Layout", "Design Services", "Job", "Design flyers, posters, business cards, and print-ready layouts"),
            preset("Business Cards & Flyers", "Print Products", "Set", "Print business cards, flyers, invitations, and promotional sheets"),
            preset("School Notes & Exam Pack Preparation", "School Services", "Set", "Type, print, collate, and staple school notes or exam packs"),
            preset("Book Covering & Labelling", "Book Services", "Book", "Cover, label, and protect school or office books"),
            preset("Photo Printing", "Photography", "Photo", "Print customer photos at selected size and finish"),
            preset("Passport / Visa Photo", "Photography", "Set", "Capture, crop, and print passport or visa photos to specified dimensions"),
            preset("USB / Memory Card File Transfer", "Computer Services", "Job", "Transfer customer-authorized files between storage devices"),
            preset("Document Binding", "Finishing", "Book", "Bind reports, projects, or other documents"),
            preset("Online Form Assistance", "Digital Services", "Form", "Help customers complete online forms"),
            preset("Biometric Passport & Visa Photo Pack", "Photography", "Set", "Multi-country compliant biometric passport & visa photo sizing and print"),
            preset("Thesis Hardcover & Gold Embossing", "Binding & Finishing", "Book", "University thesis hardcover binding with gold foil spine and cover lettering"),
            preset("TRA / BRELA / NIDA / HESLB Portal Filing", "Government Portal Services", "Application", "End-to-end e-filing assistance for tax, business registration, NIDA, and loan portals"),
            preset("Official Document Translation & Typesetting", "Typing & Documentation", "Page", "Bilingual document translation, certified formatting, and clean typesetting"),
            preset("Bulk School Exam Typing & Duplication", "School Services", "Set", "Exam paper typesetting, stencil/duplex duplication, and sealed class packaging"),
            preset("NCR Serial Numbered Book Printing", "NCR & Business Forms", "Book", "Sequential serial-numbered duplicate and triplicate carbonless receipt/LPO books"),
            preset("Booklet & Pamphlet Signature Imposition", "Binding & Finishing", "Book", "4-up signature imposition, folding, and saddle-stitch finishing for booklets"),
            preset("Architectural & Engineering Plan Plotting", "Large Format Printing", "Page", "High-precision A0/A1/A2 CAD architectural drawing and engineering blueprint plotting"),
            preset("PVC Student & Staff Smart ID Batch", "Card & Stamp Services", "Card", "Batch PVC ID card layout, QR/barcode serialization, and dual-sided thermal print"),
            preset("Document OCR & Digital Archiving", "Digital Services", "Document", "High-speed batch scanning, searchable PDF OCR conversion, and cloud archiving"),
            preset("Academic Project & Research Makeover", "Typing & Documentation", "Document", "APA/Harvard citation formatting, table of contents automation, and print prep"),
            preset("Manuscript Proofreading", "Typing & Documentation", "Page", "Correct spelling, grammar, punctuation and consistency without changing author meaning"),
            preset("Data Entry & Spreadsheet Preparation", "Office Support", "Row", "Enter customer-provided data into spreadsheets or structured forms"),
            preset("Excel Spreadsheet Formatting", "Office Support", "Workbook", "Format sheets, tables, print areas, formulas supplied by customer and page setup"),
            preset("PowerPoint Presentation Preparation", "Office Support", "Slide", "Create and format presentation slides from customer-provided content"),
            preset("Table of Contents & Index", "Typing & Documentation", "Document", "Generate or format table of contents, headings, page numbering and index"),
            preset("Document Printing Duplex", "Copying & Printing", "Page", "Print approved files double-sided with specified paper and orientation"),
            preset("Document Printing N-up", "Copying & Printing", "Sheet", "Impose multiple document pages on one physical sheet"),
            preset("Bulk Digital Print Run", "Copying & Printing", "Job", "Short-run digital production with quantity, stock and finishing quoted"),
            preset("Offset Print Job", "Commercial Printing", "Job", "High-volume print production for books, forms, flyers and collateral; quotation required"),
            preset("Large Format Poster Printing", "Large Format Printing", "Poster", "Print posters in specified dimensions and media"),
            preset("Banner & Roll-up Printing", "Large Format Printing", "Piece", "Produce banners, roll-up displays and event backdrops; quotation required"),
            preset("Signboard & Shop Sign Printing", "Signage", "Piece", "Print or coordinate indoor and outdoor signage"),
            preset("Sticker & Label Printing", "Print Products", "Sheet", "Print product labels, address stickers, barcode or QR labels"),
            preset("Invitation & Greeting Card Printing", "Print Products", "Set", "Design or print wedding, event, greeting and invitation cards"),
            preset("Certificate Printing", "Print Products", "Piece", "Print certificates on selected paper with optional personalization"),
            preset("Letterhead & Envelope Printing", "Business Printing", "Set", "Print branded letterheads and envelopes from approved artwork"),
            preset("Receipt, Invoice & LPO Book Printing", "Business Forms", "Book", "Print numbered receipt, invoice, quotation, delivery note or LPO books"),
            preset("Duplicate / Triplicate NCR Book", "Business Forms", "Book", "Produce carbonless duplicate or triplicate forms with specified numbering"),
            preset("Ticket & Voucher Printing", "Business Forms", "Set", "Print tickets, coupons, vouchers or controlled serial batches"),
            preset("Calendar & Diary Printing", "Print Products", "Set", "Print desk/wall calendars, diaries and planners"),
            preset("Book / Exercise Book Customization", "School Services", "Book", "Customize covers, school identity and selected pages for exercise books"),
            preset("Booklet Folding & Saddle Stitch", "Finishing", "Book", "Fold and saddle-stitch booklets after imposition"),
            preset("Perfect Binding", "Binding & Finishing", "Book", "Glue-bind books, reports and manuals with soft covers"),
            preset("Wire-O Binding", "Binding & Finishing", "Book", "Bind documents using wire-o binding"),
            preset("Hardcover / Case Binding", "Binding & Finishing", "Book", "Case-bind books or projects with hard covers"),
            preset("Paper Cutting & Trimming", "Finishing", "Cut", "Trim paper, cards and printed jobs to final dimensions"),
            preset("Paper Folding", "Finishing", "Set", "Fold sheets, leaflets, brochures or inserts to selected format"),
            preset("Creasing & Perforation", "Finishing", "Sheet", "Crease or perforate printed sheets for clean folding or tear-off"),
            preset("Numbering & Variable Data", "Finishing", "Set", "Apply sequential numbering or customer-approved variable information"),
            preset("Foil Stamping & Embossing", "Finishing", "Job", "Coordinate foil, embossing or debossing for premium print products"),
            preset("Print Proof & Preflight Check", "Prepress", "File", "Check file dimensions, bleed, fonts, resolution and print readiness"),
            preset("Artwork Redraw & Vectorization", "Design Services", "Artwork", "Recreate customer-authorized low-resolution artwork as print-ready vector"),
            preset("Logo Design & Brand Stationery", "Design Services", "Job", "Design logo or coordinated business stationery artwork"),
            preset("Social Media Poster Design", "Design Services", "Artwork", "Create digital promotional artwork for customer channels"),
            preset("Photo Editing & Retouching", "Photography", "Photo", "Crop, retouch and prepare customer-owned photographs for print"),
            preset("Photo ID Card & Membership Card", "Card & Stamp Services", "Card", "Personalize and print membership, access or staff cards"),
            preset("QR Code & Barcode Generation", "Digital Services", "Code", "Generate and place customer-specified QR codes or barcodes in print artwork"),
            preset("Cloud Upload / Download Assistance", "Digital Services", "Job", "Assist with customer-authorized file transfer to or from cloud storage"),
            preset("Email Account & Document Setup", "Computer Services", "Job", "Help configure basic email and organize customer-provided documents"),
            preset("Typing From Handwritten Notes", "Typing & Documentation", "Page", "Transcribe legible handwritten material into an editable document"),
            preset("Audio Transcription", "Typing & Documentation", "Minute", "Transcribe customer-authorized audio into text; quote by duration and complexity"),
            preset("Kiswahili / English Typesetting", "Typing & Documentation", "Page", "Typeset supplied Kiswahili or English content with language-specific characters"),
            preset("School Application & Online Registration", "Digital Services", "Application", "Assist customer with school, college or institution portal application"),
            preset("Job Application & CV Submission", "Digital Services", "Application", "Assist with job portal application and upload using customer-approved information"),
            preset("Government / Institutional E-Service Support", "Digital Services", "Application", "Guided assistance for official portals; customer verifies details and submits/authorizes"),
            preset("Document Emailing & WhatsApp Delivery", "Digital Services", "Job", "Send completed customer files through customer-approved email or messaging channel"),
            preset("File Backup to Customer Media", "Computer Services", "Job", "Copy and verify customer-authorized files to USB or other supplied media"),
            preset("Printer Setup & Troubleshooting", "Computer Services", "Visit", "Basic printer connection, driver setup and user-level troubleshooting"),
            preset("Computer Typing Workstation Rental", "Computer Services", "Hour", "Rent workstation time with clearly configured hourly rate"),
            preset("Paper / Print Consultation", "Consulting", "Session", "Recommend paper size, GSM, colour, print method and finishing based on job requirements"),
            preset("Print Job Packaging & Delivery Prep", "Fulfilment", "Order", "Sort, count, package and label completed print orders"),
            preset("Institutional Stationery Supply Quote", "Supply Services", "Quote", "Prepare itemized sourcing quote for school or office stationery; prices and availability confirmed"),
            preset("School / Office Bulk Delivery", "Delivery", "Delivery", "Deliver confirmed stationery and print orders to customer location"),
            preset("Custom Promotional Merchandise", "Promotional Printing", "Job", "Arrange branded mugs, pens, notebooks, lanyards, bags or other approved merchandise; quote required"),
            preset("T-shirt / Textile Transfer Printing", "Promotional Printing", "Piece", "Coordinate screen, heat-transfer, DTF or sublimation apparel printing; quote by artwork and quantity"),
            preset("Laser Cutting / Engraving Coordination", "Specialty Services", "Job", "Accept and quote approved engraving or cutting jobs through equipped production partner"),
            preset("Print-on-demand Book Publishing Prep", "Publishing", "Book", "Prepare manuscript, cover, pagination and print specification for short-run book production"),
            preset("ISBN / Publishing Metadata Assistance", "Publishing", "Job", "Assist author with metadata and publishing preparation; official registration remains customer-authorized"),
            preset("Document Shredding / Secure Disposal", "Office Support", "Kg", "Arrange secure disposal of customer-authorized confidential paper under agreed handling")
        ),
        IndustryProfile.SERVICES to listOf(
            preset("Professional Consultation", "Consulting", "Hour", "Provide a scheduled professional consultation"),
            preset("Bookkeeping Service", "Business Support", "Month", "Record and organise customer business transactions"),
            preset("Business Training", "Training", "Session", "Deliver training to an individual or team"),
            preset("On-site Maintenance", "Maintenance", "Visit", "Provide scheduled maintenance at the customer site"),
            preset("Project-based Service", "Professional Services", "Project", "Deliver an agreed professional project")
            preset("Website Development", "Digital & IT", "Project", "Design and implement a business website"),
            preset("Mobile Application Development", "Digital & IT", "Project", "Build or maintain a mobile application"),
            preset("IT Helpdesk Support", "Digital & IT", "Ticket", "Provide remote or on-site technical support"),
            preset("Cybersecurity Assessment", "Digital & IT", "Assessment", "Coordinate an authorized security review"),
            preset("Router and Firewall Setup", "Telecommunications", "Job", "Configure business network edge equipment"),
            preset("CCTV Installation", "Security & Safety", "Camera", "Install approved CCTV equipment"),
            preset("Access Control Installation", "Security & Safety", "Door", "Install access control equipment"),
            preset("Solar System Installation", "Energy & Environment", "System", "Install an appropriately specified solar system"),
            preset("Solar System Maintenance", "Energy & Environment", "Visit", "Inspect and maintain solar installations"),
            preset("Water Pump Installation", "Energy & Environment", "Job", "Install water pump systems"),
            preset("Water Tank Installation", "Energy & Environment", "Tank", "Install water storage tanks"),
            preset("House Cleaning", "Cleaning & Maintenance", "Visit", "Provide residential cleaning"),
            preset("Office Cleaning", "Cleaning & Maintenance", "Visit", "Provide scheduled office cleaning"),
            preset("Carpet and Sofa Cleaning", "Cleaning & Maintenance", "Item", "Clean carpets or upholstered furniture"),
            preset("Pest Control Coordination", "Cleaning & Maintenance", "Visit", "Coordinate licensed pest control service"),
            preset("Landscaping and Gardening", "Cleaning & Maintenance", "Visit", "Maintain gardens and landscapes"),
            preset("Event Planning", "Events & Hospitality", "Event", "Plan and coordinate an event"),
            preset("Event Catering", "Events & Hospitality", "Guest", "Provide event catering"),
            preset("Venue Booking Coordination", "Events & Hospitality", "Booking", "Coordinate venue booking"),
            preset("Sound System Hire", "Rental & Equipment", "Day", "Rent sound equipment"),
            preset("Tent and Chair Hire", "Rental & Equipment", "Event", "Rent event tents and chairs"),
            preset("Generator Hire", "Rental & Equipment", "Day", "Rent a generator with agreed terms"),
            preset("Vehicle Hire", "Transport & Vehicle", "Day", "Arrange vehicle hire"),
            preset("Motorcycle Hire", "Transport & Vehicle", "Day", "Arrange motorcycle hire"),
            preset("Courier and Parcel Delivery", "Logistics & Delivery", "Parcel", "Collect and deliver parcels"),
            preset("Furniture Moving", "Logistics & Delivery", "Trip", "Move household or office goods"),
            preset("Freight Coordination", "Logistics & Delivery", "Shipment", "Coordinate cargo transportation"),
            preset("Bookkeeping and Reconciliation", "Financial & Business", "Month", "Maintain books and reconcile accounts"),
            preset("Payroll Preparation", "Financial & Business", "Payroll", "Prepare payroll records from approved inputs"),
            preset("Business Registration Assistance", "Government & Administration", "Application", "Assist with business registration paperwork"),
            preset("Licence Renewal Assistance", "Government & Administration", "Application", "Assist with licence renewal documentation"),
            preset("Insurance Claim Documentation", "Insurance Support", "Claim", "Organize supporting documents for an insurance claim"),
            preset("Motor Insurance Assistance", "Insurance Support", "Policy", "Assist with motor insurance application paperwork"),
            preset("Haircut and Styling", "Beauty & Personal Care", "Visit", "Provide barbering or hair styling"),
            preset("Manicure and Pedicure", "Beauty & Personal Care", "Visit", "Provide nail care services"),
            preset("Fitness Coaching", "Health & Wellness Support", "Session", "Provide fitness coaching by qualified personnel"),
            preset("Medical Appointment Coordination", "Health & Wellness Support", "Appointment", "Coordinate appointments with licensed providers"),
            preset("Construction Cost Estimation", "Construction & Engineering", "Project", "Prepare construction cost estimates"),
            preset("Plumbing Services", "Construction & Engineering", "Job", "Provide plumbing installation or repair"),
            preset("Electrical Installation", "Construction & Engineering", "Job", "Provide electrical work through qualified personnel"),
            preset("Farm Tractor Hiring", "Agriculture & Livestock", "Hour", "Hire tractor and operator for farm work"),
            preset("Crop Harvesting Service", "Agriculture & Livestock", "Acre", "Provide crop harvesting support"),
            preset("Recruitment Assistance", "Professional & HR", "Vacancy", "Coordinate recruitment administration"),
            preset("Tender Documentation", "Professional & HR", "Tender", "Prepare tender submission documents"),
            preset("Translation and Interpretation", "Professional & HR", "Page", "Provide translation or interpretation"),
        ),
        IndustryProfile.ECOMMERCE to listOf(
            preset("E-commerce Order Fulfilment", "Fulfilment", "Order", "Pick, pack, and prepare online orders for dispatch"),
            preset("Online Store Setup", "Digital Services", "Store", "Set up product listings and basic store settings"),
            preset("Product Photography", "Content Services", "Product", "Photograph products for online listings"),
            preset("Returns Processing", "After-sales Services", "Return", "Inspect and process eligible customer returns"),
            preset("E-commerce Delivery", "Delivery", "Delivery", "Deliver online orders to customers")
        )
    )

    fun forProfiles(profiles: Set<IndustryProfile>): List<BusinessServicePreset> =
        profiles.flatMap { presetsByProfile[it].orEmpty() }.distinctBy { it.name }

    fun supportedProfiles(): Set<IndustryProfile> = presetsByProfile.keys

    fun supportedUnitsForProfiles(profiles: Set<IndustryProfile>): List<String> {
        val catalogUnits = forProfiles(profiles).map { it.unit }.distinct()
        val baseUnits = when {
            IndustryProfile.PHARMACY in profiles || IndustryProfile.HEALTHCARE in profiles ->
                listOf("Prescription", "Visit", "Test", "Appointment", "Delivery", "Session", "Dose", "Package")
            IndustryProfile.STATIONERY in profiles || IndustryProfile.STATIONERY_AND_SERVICES in profiles ->
                listOf("Page", "Copy", "Print", "Set", "Book", "Photo", "File", "Application", "Design", "Job", "Piece", "Document", "Delivery")
            IndustryProfile.RESTAURANT in profiles || IndustryProfile.HOSPITALITY in profiles ->
                listOf("Order", "Plate", "Event", "Visit", "Load", "Hour", "Trip", "Table")
            else -> listOf("Job", "Session", "Hour", "Day", "Visit", "Item", "Order", "Delivery", "Service")
        }
        return (catalogUnits + baseUnits).distinct().sortedWith(compareBy<String> { it.lowercase() })
    }

    fun normalizeServiceUnit(unit: String, profiles: Set<IndustryProfile>): String {
        val clean = unit.trim().take(40)
        if (clean.isBlank()) return "Service"
        val allowed = supportedUnitsForProfiles(profiles).toSet()
        return if (allowed.any { it.equals(clean, ignoreCase = true) }) {
            allowed.first { it.equals(clean, ignoreCase = true) }
        } else clean
    }

    private fun preset(name: String, category: String, unit: String, description: String, defaultSellingPriceTzs: Long? = null) =
        BusinessServicePreset(name, category, unit, description, defaultSellingPriceTzs)
}
