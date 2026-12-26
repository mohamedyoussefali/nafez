import csv, random, subprocess, os, sys
from PIL import Image, ImageDraw, ImageFont
csv.field_size_limit(10**9)
rows=[]
with open('/downloads/nafez-drugs-2026-12-21.csv',newline='',encoding='utf-8-sig') as f:
    for k,d in enumerate(csv.DictReader(f), start=1):
        try: d['iid']=int(d['id'])
        except: d['iid']=k
        if len(d['arabic'].strip())>6 and len(d['arabic'])<46: rows.append(d)
random.seed(11)
pick=random.sample(rows,30)
FA='/tmp/nafez/assets/fonts/Almarai-ExtraBold.ttf'
junk=["جمهورية مصر العربية","سعر الجمهور","اقراص","شراب","جم","للاطفال","حكمة","ادوية","20","نكهة فراولة"]
os.makedirs('/tmp/boxes',exist_ok=True)
lines=[]; owner=[]
for i,d in enumerate(pick):
    img=Image.new('RGB',(1000,700),'white')
    dr=ImageDraw.Draw(img)
    f_big=ImageFont.truetype(FA,58); f_mid=ImageFont.truetype(FA,34); f_sm=ImageFont.truetype(FA,26)
    ar=d['arabic'].strip()
    if len(ar)>24:
        cut=ar.rfind(' ',0,24)
        if cut<8: cut=24
        dr.text((500,90),ar[:cut],font=f_big,fill='black',anchor='mm')
        dr.text((500,165),ar[cut:].strip(),font=f_big,fill='black',anchor='mm')
    else:
        dr.text((500,120),ar,font=f_big,fill='black',anchor='mm')
    dr.text((500,240),(d['name'] or '').upper()[:40],font=f_mid,fill='black',anchor='mm')
    dr.text((500,300),(d['company'] or '')[:34],font=f_sm,fill='black',anchor='mm')
    dr.text((500,360),random.choice(junk)+"  "+random.choice(junk),font=f_sm,fill='black',anchor='mm')
    dr.text((500,420),"سعر الجمهور "+str(random.randint(10,400))+" جنيه",font=f_sm,fill='black',anchor='mm')
    img.save('/tmp/boxes/b%02d.png'%i)
    out='/tmp/boxes/b%02d'%i
    subprocess.run(['tesseract','/tmp/boxes/b%02d.png'%i,out,'-l','ara+eng','--psm','6'],env={**os.environ,'TESSDATA_PREFIX':'/tmp/tessdata'},stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    try: txt=open(out+'.txt',encoding='utf-8').read()
    except: txt=''
    for L in txt.splitlines():
        L=L.strip()
        if len(L)>=4:
            lines.append(L); owner.append(i)
print("images",len(pick),"lines",len(lines))
p=subprocess.run(['/tmp/tc/jdk-17.0.21.1+2/bin/java','-Dfile.encoding=UTF-8','-cp','/tmp/outl','com.nafez.app.DrugSearchTest','--lines','/downloads/nafez-drugs-2026-12-21.csv'],
                 input="\n".join(lines),capture_output=True,text=True)
res=p.stdout.splitlines()
top1=[set() for _ in pick]; top3=[set() for _ in pick]
seen=0
for row in res:
    if '\t' not in row: continue
    kk,ids_s = row.split('\t',1)
    k=int(kk)-1
    if k<0 or k>=len(lines): continue
    seen+=1
    ids=[x for x in ids_s.split(',') if x]
    for j,idv in enumerate(ids[:3]):
        top3[owner[k]].add(int(idv))
        if j==0: top1[owner[k]].add(int(idv))
print("aligned rows", seen, "of", len(lines))
ok3=sum(1 for i,d in enumerate(pick) if d['iid'] in top3[i])
ok1=sum(1 for i,d in enumerate(pick) if d['iid'] in top1[i])
print("right drug shown (top-3 union):",ok3,"/",len(pick))
print("right drug as a line's top-1:",ok1,"/",len(pick))
for i,d in enumerate(pick):
    flag='OK ' if d['iid'] in top3[i] else 'MISS'
    print(flag, d['arabic'][:34], "| ids:", sorted(top3[i])[:4])
