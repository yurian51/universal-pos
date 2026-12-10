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
            preset("Academic Project & Research Makeover", "Typing & Documentation", "Document", "APA/Harvard citation formatting, table of contents automation, and print prep")
        ),
        IndustryProfile.SERVICES to listOf(
            preset("Professional Consultation", "Consulting", "Hour", "Provide a scheduled professional consultation"),
            preset("Bookkeeping Service", "Business Support", "Month", "Record and organise customer business transactions"),
            preset("Business Training", "Training", "Session", "Deliver training to an individual or team"),
            preset("On-site Maintenance", "Maintenance", "Visit", "Provide scheduled maintenance at the customer site"),
            preset("Project-based Service", "Professional Services", "Project", "Deliver an agreed professional project")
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
