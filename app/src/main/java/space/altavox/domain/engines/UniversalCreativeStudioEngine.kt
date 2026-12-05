package space.altavox.domain.engines
import java.security.MessageDigest
enum class CreativeQrModuleStyle { SQUARE, ROUNDED, DOTS }
enum class CreativeStudioMode { SIMPLE, ADVANCED, PROFESSIONAL }
enum class CreativeTemplateCategory { CLASSIC, CORPORATE, PREMIUM, CREATIVE, FUTURISTIC }
data class CreativeQrTemplate(val id:String,val name:String,val category:CreativeTemplateCategory,val foregroundStart:String,val foregroundEnd:String,val background:String,val moduleStyle:CreativeQrModuleStyle,val description:String)
data class CreativeQrDesign(val templateId:String,val foregroundStart:String,val foregroundEnd:String,val background:String="#FFFFFF",val moduleStyle:CreativeQrModuleStyle=CreativeQrModuleStyle.ROUNDED,val quietZoneModules:Int=4,val centerLabel:String="")
data class CreativeCertificateRecord(val certificateId:String,val issuerBusinessId:String,val subjectLabel:String,val title:String,val issuedAtIso:String,val expiresAtIso:String="",val status:String="ACTIVE")
/** Tenant-neutral catalog and offline renderer. Persist selections against the active business. */
object UniversalCreativeStudioEngine {
 private val hexColor=Regex("^#[0-9A-Fa-f]{6}$")
 private fun luminance(hex:String):Double {
  val rgb=hex.substring(1).chunked(2).map { it.toInt(16)/255.0 }.map { if(it<=0.04045) it/12.92 else Math.pow((it+0.055)/1.055,2.4) }
  return 0.2126*rgb[0]+0.7152*rgb[1]+0.0722*rgb[2]
 }
 private fun contrastRatio(a:String,b:String):Double {
  val x=luminance(a);val y=luminance(b)
  return (maxOf(x,y)+0.05)/(minOf(x,y)+0.05)
 }
 val templates=listOf(
  CreativeQrTemplate("classic_mono","Classic Mono",CreativeTemplateCategory.CLASSIC,"#111827","#111827","#FFFFFF",CreativeQrModuleStyle.SQUARE,"High-contrast black and white"),
  CreativeQrTemplate("ocean_dots","Ocean Dots",CreativeTemplateCategory.CREATIVE,"#0E7490","#1D4ED8","#FFFFFF",CreativeQrModuleStyle.DOTS,"Cyan-to-blue dotted modules"),
  CreativeQrTemplate("aurora","Aurora Gradient",CreativeTemplateCategory.CREATIVE,"#0E7490","#6D28D9","#FFFFFF",CreativeQrModuleStyle.ROUNDED,"Cool multicolor gradient"),
  CreativeQrTemplate("royal_gold","Royal Gold",CreativeTemplateCategory.PREMIUM,"#FDE68A","#B7791F","#111111",CreativeQrModuleStyle.ROUNDED,"Gold on deep charcoal"),
  CreativeQrTemplate("corporate_navy","Corporate Navy",CreativeTemplateCategory.CORPORATE,"#0F172A","#2563EB","#FFFFFF",CreativeQrModuleStyle.SQUARE,"Formal corporate identity"),
  CreativeQrTemplate("emerald","Emerald Business",CreativeTemplateCategory.CORPORATE,"#065F46","#10B981","#FFFFFF",CreativeQrModuleStyle.ROUNDED,"Green business palette"),
  CreativeQrTemplate("ruby","Ruby Accent",CreativeTemplateCategory.PREMIUM,"#7F1D1D","#EF4444","#FFFFFF",CreativeQrModuleStyle.ROUNDED,"Warm premium red"),
  CreativeQrTemplate("violet_neon","Violet Neon",CreativeTemplateCategory.FUTURISTIC,"#C4B5FD","#67E8F9","#0B1020",CreativeQrModuleStyle.DOTS,"Neon-inspired dark treatment"),
  CreativeQrTemplate("slate_minimal","Slate Minimal",CreativeTemplateCategory.CLASSIC,"#334155","#64748B","#F8FAFC",CreativeQrModuleStyle.ROUNDED,"Quiet neutral palette"),
  CreativeQrTemplate("sunrise","African Sunrise",CreativeTemplateCategory.CREATIVE,"#B45309","#DC2626","#FFFDF7",CreativeQrModuleStyle.DOTS,"Warm earth-inspired palette"),
  CreativeQrTemplate("ice_blue","Ice Blue",CreativeTemplateCategory.CORPORATE,"#0369A1","#075985","#FFFFFF",CreativeQrModuleStyle.ROUNDED,"Light blue corporate palette"),
  CreativeQrTemplate("obsidian_luxe","Obsidian Luxe",CreativeTemplateCategory.PREMIUM,"#FBBF24","#F59E0B","#09090B",CreativeQrModuleStyle.SQUARE,"Black and amber premium palette")
 )
 fun template(id:String)=templates.firstOrNull{it.id==id}
 fun designFor(id:String)=template(id)?.let{CreativeQrDesign(it.id,it.foregroundStart,it.foregroundEnd,it.background,it.moduleStyle)}
 fun validate(d:CreativeQrDesign)=buildList {
  if(template(d.templateId)==null)add("Unknown template")
  if(!hexColor.matches(d.foregroundStart))add("Invalid start color")
  if(!hexColor.matches(d.foregroundEnd))add("Invalid end color")
  if(!hexColor.matches(d.background))add("Invalid background color")
  if(hexColor.matches(d.foregroundStart)&&hexColor.matches(d.background)&&contrastRatio(d.foregroundStart,d.background)<4.5)add("Start color contrast is too low for reliable scanning")
  if(hexColor.matches(d.foregroundEnd)&&hexColor.matches(d.background)&&contrastRatio(d.foregroundEnd,d.background)<4.5)add("End color contrast is too low for reliable scanning")
  if(d.quietZoneModules !in 4..12)add("Quiet zone must be between 4 and 12 modules")
  if(d.centerLabel.length>32)add("Center label is too long")
 }
 /** Finder patterns remain square while data modules support square, rounded or dot styling. */
 fun renderQrSvg(payload:String,design:CreativeQrDesign,modulePx:Int=8):String {
  require(payload.isNotBlank()){"QR payload must not be blank"}
  require(validate(design).isEmpty()){validate(design).joinToString()}
  require(modulePx in 2..24)
  val matrix=CommerceIdentityEngine.encodeQrMatrix(payload);val n=matrix.size;val quiet=design.quietZoneModules
  val total=n+quiet*2;val dim=total*modulePx;val sb=StringBuilder()
  sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$dim\" height=\"$dim\" viewBox=\"0 0 $total $total\">")
  sb.append("<defs><linearGradient id=\"qrGradient\" x1=\"0%\" y1=\"0%\" x2=\"100%\" y2=\"100%\"><stop offset=\"0%\" stop-color=\"${design.foregroundStart}\"/><stop offset=\"100%\" stop-color=\"${design.foregroundEnd}\"/></linearGradient></defs>")
  sb.append("<rect width=\"100%\" height=\"100%\" fill=\"${design.background}\"/>")
  for(r in 0 until n)for(c in 0 until n)if(matrix[r][c]){
   val x=c+quiet;val y=r+quiet;val finder=(r<8&&c<8)||(r<8&&c>=n-8)||(r>=n-8&&c<8)
   val color=if(finder)design.foregroundStart else "url(#qrGradient)"
   when {
    finder||design.moduleStyle==CreativeQrModuleStyle.SQUARE->sb.append("<rect x=\"$x\" y=\"$y\" width=\"1\" height=\"1\" fill=\"$color\"/>")
    design.moduleStyle==CreativeQrModuleStyle.ROUNDED->sb.append("<rect x=\"$x\" y=\"$y\" width=\"1\" height=\"1\" rx=\"0.28\" fill=\"$color\"/>")
    else->sb.append("<circle cx=\"${x+0.5}\" cy=\"${y+0.5}\" r=\"0.38\" fill=\"$color\"/>")
   }
  }
  sb.append("</svg>");return sb.toString()
 }
 /** Public QR reference excludes recipient name and other personal data. */
 fun buildCertificatePayload(record:CreativeCertificateRecord):String {
  require(record.certificateId.isNotBlank()&&record.issuerBusinessId.isNotBlank())
  val canonical=listOf(record.issuerBusinessId,record.certificateId,record.title,record.issuedAtIso,record.expiresAtIso,record.status).joinToString("|")
  val digest=MessageDigest.getInstance("SHA-256").digest(canonical.toByteArray(Charsets.UTF_8)).joinToString(""){"%02X".format(it)}.take(20)
  return "UPOS|CERT|${record.certificateId}|$digest"
 }
}
