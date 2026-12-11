package com.pdfmasterpro.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.widget.*
import android.view.View
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.*

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var image: ImageView
    private lateinit var status: TextView
    private var uri: Uri? = null
    private var page = 0
    private var dark = false
    private var zoom = 1f
    private var pending: ByteArray? = null
    private var edited = false
    private var ad: InterstitialAd? = null
    private var lastAd = 0L
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        PDFBoxResourceLoader.init(this)
        MobileAds.initialize(this) { loadAd() }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12,32,12,12) }
        setContentView(root)
        status = TextView(this).apply { text = "PDF Master Pro"; textSize = 22f }
        root.addView(status)
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = HorizontalScrollView(this)
        val bar = LinearLayout(this)
        scroll.addView(bar); root.addView(scroll)
        fun button(label: String, action: () -> Unit) { bar.addView(Button(this).apply { text = label; setOnClickListener { safe(action) } }) }
        button("Open") { pick(1,"application/pdf") }
        button("Recent") { val s = getPreferences(0).getString("recent",null); if(s!=null) open(Uri.parse(s)) else toast("No recent PDF") }
        button("Previous") { if(page>0){page--;render()} }
        button("Next") { page++;render() }
        button("Zoom") { zoom=if(zoom>=3f) 1f else zoom+0.5f; render() }
        button("Night") { dark=!dark; render() }
        button("Bookmark") { uri?.let { getPreferences(0).edit().putInt("bookmark:"+it,page).apply();toast("Bookmark saved") } }
        button("Go bookmark") { uri?.let { page=getPreferences(0).getInt("bookmark:"+it,0);render() } }
        button("Add text") { prompt("Text to add") { t -> modify { d -> PDPageContentStream(d,d.getPage(page),PDPageContentStream.AppendMode.APPEND,true,true).use { c -> c.beginText();c.setFont(PDType1Font.HELVETICA,16f);c.newLineAtOffset(36f,36f);c.showText(t);c.endText() } } } }
        button("Watermark") { prompt("Watermark text") { t -> modify { d -> for(p in d.pages) PDPageContentStream(d,p,PDPageContentStream.AppendMode.APPEND,true,true).use { c -> c.beginText();c.setFont(PDType1Font.HELVETICA,28f);c.setNonStrokingColor(160,160,160);c.newLineAtOffset(36f,p.mediaBox.height/2);c.showText(t);c.endText() } } } }
        button("Import image/sign") { pick(2,"image/*") }
        button("Rotate") { modify { d -> val p=d.getPage(page);p.rotation=(p.rotation+90)%360 } }
        button("Delete page") { modify { d -> require(d.numberOfPages>1);d.removePage(page);page=0 } }
        button("Move page first") { modify { d -> if(page>0){val p=d.getPage(page);d.pages.remove(p);d.pages.insertBefore(p,d.getPage(0));page=0} } }
        button("Merge") { pick(3,"application/pdf") }
        button("Extract page") { document().use { d -> PDDocument().use { out -> out.importPage(d.getPage(page)); stage(out,false) } } }
        button("Image to PDF") { pick(4,"image/*") }
        button("Save PDF") { if(pending==null) toast("No changes to save") else startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/pdf").putExtra(Intent.EXTRA_TITLE,"edited.pdf"),5) }
        image=ImageView(this).apply { adjustViewBounds=true; scaleType=ImageView.ScaleType.FIT_CENTER }
        val reader=ScrollView(this);reader.addView(image);root.addView(reader,LinearLayout.LayoutParams(-1,0,1f))
    }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    private fun safe(action:()->Unit){try{action()}catch(e:Exception){toast(e.message?:"Operation failed")}}
    private fun prompt(title:String, action:(String)->Unit){val field=EditText(this);AlertDialog.Builder(this).setTitle(title).setView(field).setPositiveButton("OK"){_,_->safe{action(field.text.toString())}}.setNegativeButton("Cancel",null).show()}
    private fun pick(code:Int,mime:String){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE),code)}
    private fun open(u:Uri){uri=u;pending=null;edited=false;page=getPreferences(0).getInt("page:"+u,0);getPreferences(0).edit().putString("recent",u.toString()).apply();render()}
    private fun document():PDDocument { val bytes=pending;return if(bytes!=null) PDDocument.load(bytes) else contentResolver.openInputStream(requireNotNull(uri))!!.use{PDDocument.load(it)} }
    private fun stage(d:PDDocument, isEdit:Boolean){val out=java.io.ByteArrayOutputStream();d.save(out);pending=out.toByteArray();edited=isEdit;render()}
    private fun modify(action:(PDDocument)->Unit){document().use{d->action(d);stage(d,true)}}
    private fun render(){val bytes=pending;val u=uri;if(bytes==null&&u==null)return
        val temp=java.io.File.createTempFile("preview",".pdf",cacheDir)
        try { if(bytes!=null)temp.writeBytes(bytes) else contentResolver.openInputStream(u!!)!!.use{input->temp.outputStream().use{input.copyTo(it)}}
        android.os.ParcelFileDescriptor.open(temp,android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r -> page=page.coerceIn(0,r.pageCount-1);r.openPage(page).use { p ->
                val scale=(zoom*2).coerceAtMost(4f);val w=(p.width*scale).toInt().coerceIn(1,3000);val h=(p.height*scale).toInt().coerceIn(1,4000)
                val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);image.setImageBitmap(b)
                image.colorFilter=if(dark) ColorMatrixColorFilter(floatArrayOf(-1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f)) else null
                status.text="PDF Master Pro • ${page+1}/${r.pageCount}"
            } }
        };if(bytes==null&&u!=null)getPreferences(0).edit().putInt("page:"+u,page).apply()
        } finally {temp.delete()}
    }
    private fun loadAd(){InterstitialAd.load(this,"ca-app-pub-3940256099942544/1033173712",AdRequest.Builder().build(),object:InterstitialAdLoadCallback(){override fun onAdLoaded(a:InterstitialAd){ad=a}})}
    private fun afterSave(){val now=android.os.SystemClock.elapsedRealtime();if(edited&&(lastAd==0L||now-lastAd>=180000)){ad?.let{a->ad=null;lastAd=now;a.fullScreenContentCallback=object:FullScreenContentCallback(){override fun onAdDismissedFullScreenContent(){loadAd()}};a.show(this)}}}
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(resultCode!=RESULT_OK)return;val u=data?.data?:return;safe{
        when(requestCode){
            1->{try{contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){};open(u)}
            2->{val b=contentResolver.openInputStream(u)!!.use{BitmapFactory.decodeStream(it)};modify{d->val p=d.getPage(page);val im=LosslessFactory.createFromImage(d,b);val w=minOf(180f,p.mediaBox.width-36f);PDPageContentStream(d,p,PDPageContentStream.AppendMode.APPEND,true,true).use{it.drawImage(im,18f,72f,w,w*b.height/b.width)}}}
            3->{document().use{d->contentResolver.openInputStream(u)!!.use{input->PDDocument.load(input).use{other->for(p in other.pages)d.importPage(p);stage(d,false)}}}}
            4->{val b=contentResolver.openInputStream(u)!!.use{BitmapFactory.decodeStream(it)};PDDocument().use{d->val p=com.tom_roush.pdfbox.pdmodel.PDPage();d.addPage(p);val im=LosslessFactory.createFromImage(d,b);val scale=minOf(p.mediaBox.width/b.width,p.mediaBox.height/b.height);PDPageContentStream(d,p).use{it.drawImage(im,0f,0f,b.width*scale,b.height*scale)};page=0;stage(d,false)}}
            5->{contentResolver.openOutputStream(u,"wt")!!.use{it.write(requireNotNull(pending))};toast("PDF saved");afterSave()}
        }
    }}
}
