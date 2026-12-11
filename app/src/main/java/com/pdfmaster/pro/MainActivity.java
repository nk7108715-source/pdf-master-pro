package com.pdfmaster.pro;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.*;
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font;
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory;
import com.google.android.gms.ads.*;
import com.google.android.gms.ads.interstitial.*;
import java.io.*;
import java.util.*;

public class MainActivity extends Activity {
 Uri source; PdfRenderer renderer; ParcelFileDescriptor fd; int page=0; ImageView image; TextView status; InterstitialAd ad;
 static class Mark {int page; String text; Bitmap signature; Mark(int p,String t,Bitmap s){page=p;text=t;signature=s;}}
 ArrayList<Mark> marks=new ArrayList<>();
 @Override public void onCreate(Bundle b){super.onCreate(b);PDFBoxResourceLoader.init(getApplicationContext());LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(12,32,12,12);status=new TextView(this);status.setText("PDF Master Pro • Open a PDF");root.addView(status);LinearLayout bar=new LinearLayout(this);root.addView(bar);button(bar,"Open",()->pick());button(bar,"Previous",()->{if(page>0){page--;show();}});button(bar,"Next",()->{if(renderer!=null&&page+1<renderer.getPageCount()){page++;show();}});image=new ImageView(this);image.setAdjustViewBounds(true);root.addView(image,new LinearLayout.LayoutParams(-1,0,1));LinearLayout edit=new LinearLayout(this);root.addView(edit);button(edit,"Text",()->addText());button(edit,"Sign",()->sign());button(edit,"Save",()->save());LinearLayout tools=new LinearLayout(this);root.addView(tools);button(tools,"Scan",()->camera());button(tools,"Images",()->images());button(tools,"Merge",()->merge());button(tools,"Pages",()->pages());setContentView(root);MobileAds.initialize(this,s->{});loadAd();}
 void button(LinearLayout row,String name,Runnable action){Button b=new Button(this);b.setText(name);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->action.run());}
 void loadAd(){InterstitialAd.load(this,"ca-app-pub-3940256099942544/1033173712",new AdRequest.Builder().build(),new InterstitialAdLoadCallback(){public void onAdLoaded(InterstitialAd a){ad=a;}});}
 void pick(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/pdf");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,1);}
 void show(){if(renderer==null)return;try(PdfRenderer.Page p=renderer.openPage(page)){int w=Math.min(1400,p.getWidth()*2),h=Math.max(1,w*p.getHeight()/p.getWidth());Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);p.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);Canvas c=new Canvas(b);Paint paint=new Paint(3);paint.setColor(Color.BLACK);paint.setTextSize(w*.035f);int y=(int)(h*.15);for(Mark m:marks)if(m.page==page){if(m.text!=null)c.drawText(m.text,w*.08f,y,paint);else c.drawBitmap(m.signature,null,new RectF(w*.08f,y,w*.38f,y+w*.12f),paint);y+=w*.15;}image.setImageBitmap(b);status.setText("Page "+(page+1)+" / "+renderer.getPageCount());}catch(Exception e){error(e);}}
 void addText(){if(renderer==null)return;EditText input=new EditText(this);new AlertDialog.Builder(this).setTitle("Add text (Latin characters)").setView(input).setPositiveButton("Add",(d,w)->{String t=input.getText().toString();if(t.matches("[ -~]+")){marks.add(new Mark(page,t,null));show();}else Toast.makeText(this,"Use printable Latin characters",0).show();}).setNegativeButton("Cancel",null).show();}
 void sign(){if(renderer==null)return;final Bitmap b=Bitmap.createBitmap(600,240,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);Paint p=new Paint(3);p.setColor(Color.BLACK);p.setStrokeWidth(5);p.setStrokeCap(Paint.Cap.ROUND);ImageView pad=new ImageView(this);pad.setImageBitmap(b);pad.setMinimumHeight(240);pad.setScaleType(ImageView.ScaleType.FIT_XY);pad.setOnTouchListener(new View.OnTouchListener(){float x,y;public boolean onTouch(View v,android.view.MotionEvent e){float a=e.getX()*600/v.getWidth(),z=e.getY()*240/v.getHeight();if(e.getAction()==MotionEvent.ACTION_MOVE)c.drawLine(x,y,a,z,p);x=a;y=z;pad.invalidate();return true;}});new AlertDialog.Builder(this).setTitle("Draw signature").setView(pad).setPositiveButton("Add",(d,w)->{marks.add(new Mark(page,null,b));show();}).setNegativeButton("Cancel",null).show();}
 void save(){if(source==null)return;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/pdf");i.putExtra(Intent.EXTRA_TITLE,"edited.pdf");startActivityForResult(i,2);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;try{if(request>=10){handleTool(request,data);return;}if(request==1){if(renderer!=null)renderer.close();source=data.getData();fd=getContentResolver().openFileDescriptor(source,"r");renderer=new PdfRenderer(fd);marks.clear();page=0;show();}else if(request==2){try(InputStream in=getContentResolver().openInputStream(source);PDDocument doc=PDDocument.load(in);OutputStream out=getContentResolver().openOutputStream(data.getData())){for(int n=0;n<doc.getNumberOfPages();n++){PDPage p=doc.getPage(n);float w=p.getCropBox().getWidth(),h=p.getCropBox().getHeight(),y=h*.85f;try(PDPageContentStream cs=new PDPageContentStream(doc,p,PDPageContentStream.AppendMode.APPEND,true,true)){for(Mark m:marks)if(m.page==n){if(m.text!=null){cs.beginText();cs.setFont(PDType1Font.HELVETICA,w*.035f);cs.newLineAtOffset(w*.08f,y);cs.showText(m.text);cs.endText();}else cs.drawImage(LosslessFactory.createFromImage(doc,m.signature),w*.08f,y-w*.12f,w*.30f,w*.12f);y-=w*.15f;}}}doc.save(out);}Toast.makeText(this,"PDF saved",0).show();if(ad!=null){InterstitialAd a=ad;ad=null;a.setFullScreenContentCallback(new FullScreenContentCallback(){public void onAdDismissedFullScreenContent(){loadAd();}public void onAdFailedToShowFullScreenContent(AdError e){loadAd();}});a.show(this);}}}catch(Exception e){error(e);}}
 ArrayList<Bitmap> scans=new ArrayList<>(); ArrayList<Uri> inputs=new ArrayList<>(); String operation=""; int first=0,last=0;
 void camera(){try{startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE),10);}catch(Exception e){error(e);}}
 void images(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,11);}
 void merge(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("application/pdf");i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,12);}
 void pages(){if(renderer==null)return;new AlertDialog.Builder(this).setTitle("Page tools").setItems(new String[]{"Extract current page","Delete current page","Rotate current page"},(d,n)->{operation=n==0?"extract":n==1?"delete":"rotate";first=page;exportTool();}).show();}
 void exportTool(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/pdf");i.putExtra(Intent.EXTRA_TITLE,operation+".pdf");startActivityForResult(i,13);}
 void collect(Intent d){inputs.clear();if(d.getClipData()!=null){for(int i=0;i<d.getClipData().getItemCount();i++)inputs.add(d.getClipData().getItemAt(i).getUri());}else if(d.getData()!=null)inputs.add(d.getData());}
 void scanMenu(){new AlertDialog.Builder(this).setTitle(scans.size()+" scanned pages").setItems(new String[]{"Scan another page","Save PDF","Discard scans"},(d,n)->{if(n==0)camera();else if(n==1){operation="scan";exportTool();}else scans.clear();}).show();}
 void handleTool(int req,Intent d)throws Exception{
 if(req==10){Bitmap b=(Bitmap)d.getParcelableExtra("data");if(b!=null){scans.add(b);scanMenu();}return;}
 if(req==11||req==12){collect(d);operation=req==11?"images":"merge";exportTool();return;}
 if(req!=13)return;
 try(PDDocument dest=new PDDocument();OutputStream out=getContentResolver().openOutputStream(d.getData())){
 if(operation.equals("merge")){for(Uri u:inputs){try(InputStream in=getContentResolver().openInputStream(u);PDDocument src=PDDocument.load(in)){new com.tom_roush.pdfbox.multipdf.PDFMergerUtility().appendDocument(dest,src);}}}
 else if(operation.equals("images")||operation.equals("scan")){if(operation.equals("images")){for(Uri u:inputs){try(InputStream in=getContentResolver().openInputStream(u)){Bitmap b=BitmapFactory.decodeStream(in);if(b!=null)addImagePage(dest,b);}}}else for(Bitmap b:scans)addImagePage(dest,b);}
 else {try(InputStream in=getContentResolver().openInputStream(source);PDDocument src=PDDocument.load(in)){if(operation.equals("extract"))dest.importPage(src.getPage(first));else{if(operation.equals("delete")){if(src.getNumberOfPages()==1)throw new IOException("Cannot delete only page");src.removePage(first);}else src.getPage(first).setRotation((src.getPage(first).getRotation()+90)%360);src.save(out);}}}
 if(dest.getNumberOfPages()>0)dest.save(out);
 }scans.clear();Toast.makeText(this,"PDF saved",0).show();if(ad!=null){InterstitialAd a=ad;ad=null;a.setFullScreenContentCallback(new FullScreenContentCallback(){public void onAdDismissedFullScreenContent(){loadAd();}public void onAdFailedToShowFullScreenContent(AdError e){loadAd();}});a.show(this);}
 }
 void addImagePage(PDDocument doc,Bitmap b)throws IOException{float w=595,h=w*b.getHeight()/b.getWidth();PDPage p=new PDPage(new com.tom_roush.pdfbox.pdmodel.common.PDRectangle(w,h));doc.addPage(p);try(PDPageContentStream cs=new PDPageContentStream(doc,p)){cs.drawImage(LosslessFactory.createFromImage(doc,b),0,0,w,h);}}
 void error(Exception e){Toast.makeText(this,"PDF error: "+e.getMessage(),Toast.LENGTH_LONG).show();}
 @Override protected void onDestroy(){if(renderer!=null)renderer.close();super.onDestroy();}
}
