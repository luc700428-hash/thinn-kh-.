import sys,glob,os
from PIL import Image,ImageDraw
out,cols,w=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]); fs=sys.argv[4:]
ims=[]
for f in fs:
    i=Image.open(f).convert('RGB'); i=i.resize((w,i.height*w//i.width),Image.LANCZOS); ims.append((f,i))
h=max(i.height for _,i in ims)+16; r=(len(ims)+cols-1)//cols
s=Image.new('RGB',(cols*(w+8),r*h),'#888'); d=ImageDraw.Draw(s)
for k,(f,i) in enumerate(ims): x=(k%cols)*(w+8); y=(k//cols)*h; d.text((x+2,y+2),os.path.basename(f)[:-4].encode('ascii','replace').decode(),fill='white'); s.paste(i,(x,y+15))
s.save(out,quality=88)
