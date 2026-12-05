package space.altavox.domain.engines
import org.junit.Assert.*
import org.junit.Test
class UniversalCreativeStudioEngineTest {
 @Test fun catalogOffersManyDistinctTemplates(){assertTrue(UniversalCreativeStudioEngine.templates.size>=12);assertTrue(UniversalCreativeStudioEngine.templates.map{it.category}.distinct().size>=4)}
 @Test fun templateSelectionProducesCustomizableDesign(){val d=UniversalCreativeStudioEngine.designFor("ocean_dots");assertEquals(CreativeQrModuleStyle.DOTS,d?.moduleStyle);assertEquals("#0E7490",d?.foregroundStart)}
 @Test fun everyBuiltInTemplatePassesContrastValidation(){UniversalCreativeStudioEngine.templates.forEach{template->assertTrue("${template.id}: ${UniversalCreativeStudioEngine.validate(UniversalCreativeStudioEngine.designFor(template.id)!!)}",UniversalCreativeStudioEngine.validate(UniversalCreativeStudioEngine.designFor(template.id)!!).isEmpty())}}
 @Test fun rendererProducesSvgWithQuietZoneAndGradient(){val d=UniversalCreativeStudioEngine.designFor("aurora")!!;val svg=UniversalCreativeStudioEngine.renderQrSvg("UPOS|TEST|123",d);assertTrue(svg.startsWith("<svg"));assertTrue(svg.contains("linearGradient"));assertTrue(svg.contains("viewBox"));assertTrue(svg.contains("#FFFFFF"))}
 @Test fun invalidColorsAndQuietZoneAreRejected(){val d=CreativeQrDesign("aurora","red","#000000","#FFFFFF",quietZoneModules=2);assertFalse(UniversalCreativeStudioEngine.validate(d).isEmpty())}
 @Test fun certificatePayloadDoesNotExposeSubjectName(){val r=CreativeCertificateRecord("CERT-100","tenant-1","Jane Doe","Course Completion","2026-12-05");val p=UniversalCreativeStudioEngine.buildCertificatePayload(r);assertTrue(p.startsWith("UPOS|CERT|CERT-100|"));assertFalse(p.contains("Jane Doe"))}
}