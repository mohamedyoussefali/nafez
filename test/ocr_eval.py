import csv, random, subprocess, os
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import numpy as np
csv.field_size_limit(10**9)
rows=[]
with open('/downloads/nafez-drugs-2026-12-21.csv',newline='',encoding='utf-8-sig') as f:
    for k,d in enumerate(csv.DictReader(f), start=1):
        try: d['iid']=int(d['id'])
        except: d['iid']=k
        if len(d['arabic'].strip())>6 and len(d['arabic'])<46: rows.append(d)
random.seed(23)
pick=random.sample(rows,30)
FA='/tmp/nafez/assets/fonts/Almarai-ExtraBold.ttf'
junk=["جمهورية مصر العربية","سعر الجمهور","اقراص","شراب","جم","للاطفال","حكمة","ادوية","نكهة فراولة"]
os.makedirs('/tmp/boxes2',exist_ok=True)

def ocr(path):
    out=path[:-4]
    subprocess.run(['tesseract',path,out,'-l','ara+eng','--psm','6'],env={**os.environ,'TESSDATA_PREFIX':'/tmp/tessdata'},stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try: return open(out+'.txt',encoding='utf-8').read()
    except: return ''

def match(lines):
    if not lines: return ''
    p=subprocess.run(['/tmp/tc/jdk-17.0.21.1+2/bin/java','-Dfile.encoding=UTF-8','-cp','/tmp/outl','com.nafez.app.DrugSearchTest','--lines','/downloads/nafez-drugs-2026-12-21.csv'],input="\n".join(lines),capture_output=True,text=True)
    ids=[]
    for row in p.stdout.splitlines():
        if '\t' not in row: continue
        _,s=row.split('\t',1)
        for x in s.split(','):
            if x: ids.append(int(x))
    return ids

res=[]
for i,d in enumerate(pick):
    dark = (i % 2 == 1)   # نص أبيض على خلفية غامقة
    bg='white' if not dark else (18,24,60)
    fg='black' if not dark else 'white'
    img=Image.new('RGB',(1000,700),bg); dr=ImageDraw.Draw(img)
    f_big=ImageFont.truetype(FA,58); f_mid=ImageFont.truetype(FA,34); f_sm=ImageFont.truetype(FA,26)
    ar=d['arabic'].strip()
    if len(ar)>24:
        cut=ar.rfind(' ',0,24) or 24
        dr.text((500,90),ar[:cut],font=f_big,fill=fg,anchor='mm'); dr.text((500,165),ar[cut:].strip(),font=f_big,fill=fg,anchor='mm')
    else:
        dr.text((500,120),ar,font=f_big,fill=fg,anchor='mm')
    dr.text((500,240),(d['name'] or '').upper()[:40],font=f_mid,fill=fg,anchor='mm')
    dr.text((500,300),(d['company'] or '')[:34],font=f_sm,fill=fg,anchor='mm')
    dr.text((500,420),"سعر الجمهور "+str(random.randint(10,400))+" جنيه",font=f_sm,fill=fg,anchor='mm')
    w0,h0=img.size; dd=35
    src=[(0,0),(w0,0),(w0,h0),(0,h0)]
    dst=[(dd*random.uniform(0.2,1),dd*random.uniform(0.2,1)),(w0-dd*random.uniform(0.2,1),dd*random.uniform(0.2,1)),(w0-dd*random.uniform(0.2,1),h0-dd*random.uniform(0.2,1)),(dd*random.uniform(0.2,1),h0-dd*random.uniform(0.2,1))]
    A=[];B=[]
    for (x,y),(u,v) in zip(src,dst):
        A.append([x,y,1,0,0,0,-u*x,-u*y]); B.append(u); A.append([0,0,0,x,y,1,-v*x,-v*y]); B.append(v)
    try:
        coef=np.linalg.solve(np.array(A,float),np.array(B,float)); img=img.transform((w0,h0),Image.PERSPECTIVE,tuple(coef),fillcolor=bg)
    except Exception: pass
    img=img.rotate(random.uniform(-3,3),fillcolor=bg)
    img=img.filter(ImageFilter.GaussianBlur(radius=random.uniform(0.6,1.3)))
    img=img.resize((int(w0*0.7),int(h0*0.7)))
    p1='/tmp/boxes2/s%02d.jpg'%i; img.save(p1,quality=45)
    # مسار التطبيق: صورة -> OCR -> لو مفيش نتيجة: معكوسة -> لو مفيش: وسط مكبّر
    t1=ocr(p1); ids=match([L for L in t1.splitlines() if len(L.strip())>=4])
    pass_no=1
    if d['iid'] not in ids:
        inv=Image.eval(img, lambda v: 255-v); p2='/tmp/boxes2/s%02d_inv.jpg'%i; inv.save(p2,quality=45)
        t2=ocr(p2); ids += match([L for L in t2.splitlines() if len(L.strip())>=4]); pass_no=2
    if d['iid'] not in ids:
        w,h=img.size; cw,ch=int(w*0.66),int(h*0.66)
        crop=img.crop(((w-cw)//2,(h-ch)//2,(w-cw)//2+cw,(h-ch)//2+ch)).resize((int(cw*1.5),int(ch*1.5)))
        p3='/tmp/boxes2/s%02d_crop.jpg'%i; crop.save(p3,quality=45)
        t3=ocr(p3); ids += match([L for L in t3.splitlines() if len(L.strip())>=4]); pass_no=3
    ok = d['iid'] in ids
    res.append((ok, dark, pass_no, ar))
okc=sum(1 for r in res if r[0])
print("images",len(res),"found",okc,"/",len(res))
print("dark boxes:",sum(1 for r in res if r[1]),"found",sum(1 for r in res if r[1] and r[0]))
print("light boxes:",sum(1 for r in res if not r[1]),"found",sum(1 for r in res if not r[1] and r[0]))
print("needed 2nd pass:",sum(1 for r in res if r[2]==2),"3rd pass:",sum(1 for r in res if r[2]==3))
for r in res:
    if not r[0]: print("MISS", "dark" if r[1] else "light", r[3][:34])

# ملاحظات:
# - الملف ده بيقيس المسار كامل: صور علب مولّدة -> Tesseract ara+eng -> مطابقة -> أول 3 لكل سطر.
# - محتاج tesseract مثبت و ara/eng traineddata في TESSDATA_PREFIX، وJDK 17 لتشغيل الفئات.
# - نفس منطق التطبيق: صورة، وبعدين معكوسة، وبعدين وسط مكبّر.
# - النتيجة مش وعد بصور حقيقية: الخط هنا كبير وواضح، والصور الحقيقية فيها إضاءة وزوايا وصغر.
