#!/usr/bin/env python3
"""Original scalable widget art. Small animated layer viewports avoid full-card bitmap caches."""
from pathlib import Path
from math import sin,cos,pi
import random,struct,sys
sys.path.insert(0,str(Path(__file__).resolve().parent))
import buddy_expressions as BX
ROOT=Path(__file__).resolve().parents[1];DRAW=ROOT/'app/src/main/res/drawable'
KINDS=['sun','moon','cloud','rain','snow','storm','mist','unknown'];FRAMES=48;EYE_FRAMES=48;VARIANTS=6
# r139: the moving faces (r138 had 9, now dozens) come from tools/buddy_expressions.py, for the widgets
# as 24 vector frames per face and eye layout, for the app as faces.bin (48 samples per loop).
EXPR_FRAMES=BX.WIDGET_FRAMES
def path(d,fill='#00000000',stroke=None,width=1):
    a='' if stroke is None else f' android:strokeColor="{stroke}" android:strokeWidth="{width}" android:strokeLineCap="round" android:strokeLineJoin="round"'
    return f'<path android:pathData="{d}" android:fillColor="{fill}"{a}/>'
def oval(x,y,rx,ry,color):return path(f'M{x-rx:.3f},{y:.3f}a{rx:.3f},{ry:.3f} 0,1 0,{2*rx:.3f},0a{rx:.3f},{ry:.3f} 0,1 0,{-2*rx:.3f},0',color)
def circle(x,y,r):return f'M{x-r},{y}a{r},{r} 0,1 0,{2*r},0a{r},{r} 0,1 0,{-2*r},0'
def grad(d,colors,radial=False):
    a='android:type="radial" android:centerX="43" android:centerY="35" android:gradientRadius="48"' if radial else 'android:startX="28" android:startY="18" android:endX="78" android:endY="80"'
    items=''.join(f'<item android:offset="{i/(len(colors)-1):.3f}" android:color="{c}"/>' for i,c in enumerate(colors))
    return f'<path android:pathData="{d}"><aapt:attr name="android:fillColor"><gradient {a}>{items}</gradient></aapt:attr></path>'
def body(k,day):
    s=grad(circle(50,47,45),['#40FFD879' if k=='sun' else '#34B7E6FF' if day else '#35B5B6FF','#00000000'],True)+oval(50,91,26,2.6,'#220C2445')
    if k=='sun':
        rays=' '.join(f'M{50+29*cos(i*pi/6):.3f},{45+29*sin(i*pi/6):.3f}L{50+35*cos(i*pi/6):.3f},{45+35*sin(i*pi/6):.3f}' for i in range(12))
        s+=path(rays,stroke='#FFFFD16A',width=3.6)+grad(circle(50,45,24),['#FFFFF7CC','#FFFFCE65','#FFF4944D'],True)
    elif k=='moon':
        s+=grad('M58,16C26,13 19,66 52,73C67,77 78,67 82,57C49,68 39,34 58,16Z',['#FFFFF6C5','#FFD9E8EC','#FFB9D5FF'])+oval(31.5,37.5,3.5,3.5,'#387D99C2')+oval(45.5,63.5,2.5,2.5,'#387D99C2')
    elif k=='unknown':
        s+=path('M34,26H66Q79,26 79,40V54Q79,68 65,68H35Q21,68 21,54V40Q21,26 34,26Z','#FFE4EAF1')+path('M44,40C44,31 60,31 60,41C60,47 50,47 50,53M50,59L50,59.5',stroke='#FF526B87',width=4)
    else:
        if not day:s+=oval(71,27,13,13,'#FFF0DDAC')
        colors=['#FFB9C8E3','#FF728BAA','#FF3A5379'] if k in ['rain','storm'] else ['#FFFFFFFF','#FFDFF2FF','#FFA6CFEA']
        s+=grad('M24,67C7,66 7,43 24,42C23,20 51,15 61,34C78,25 90,41 84,51C99,64 80,73 68,69L24,69Z',colors)
        if k=='mist':s+=path('M20,77H80M25,83H73',stroke='#AAB8D5E8',width=2)
        if k=='storm':s+=path('M65,69L56,81L64,80L60,90L74,75L65,76Z','#FFFFD97B')
    if k!='unknown':
        y=52 if k=='sun' else 51 if k=='moon' else 59
        s+=oval(35.5,y+1,4.5,2,'#65F0A6B5')+oval(66.5,y+1,4.5,2,'#65F0A6B5')+path('M28,39C36,25 47,25 54,28',stroke='#70FFFFFF',width=1.2)
    return s
def eyes(k,f,v=0):
    if k=='unknown':return ''
    t=f/(EYE_FRAMES-1);blink=.24+random.Random(271+v*179).random()*.47
    opening=lambda center,width:min(1,abs(t-center)/width)
    o=opening(blink,.065)
    if v in (3,5):o=min(o,opening(.82,.045))
    # A smooth excursion returns to exactly the same resting gaze at each boundary.
    focus=sin(t*pi)**2
    gx=sin(t*2*pi)*(1+v*.32);gy=sin(t*4*pi)*(.45+v*.08)*focus
    y=44 if k=='sun' else 46 if k=='moon' else 52;l,r=(37,52) if k=='moon' else (40,62);s=''
    for index,x in enumerate([l,r]):
        eye=opening(blink,.065) if v==4 and index==0 else (1 if v==4 else o)
        s+=path(f'M{x-2.2},{y}L{x+2.2},{y}',stroke='#FF283E5C',width=2.3) if eye<.23 else oval(x+gx,y+gy,2.6,3.8*eye,'#FF283E5C')+oval(x-.5+gx,y-1.6+gy,.85*eye,.85*eye,'#FFF8FCFF')
    return s+path(f'M{l+5},{y+5}Q{(l+r)/2},{y+13+.65*focus:.3f} {r-5},{y+5}',stroke='#FF283E5C',width=1.5)
def hexc(c):return f'#{c&0xFFFFFFFF:08X}'
def cmds_d(cmds):
    out=[]
    for c in cmds:
        op=c[0];v=c[1:]
        if op=='Z':out.append('Z')
        elif op in 'ML':out.append(f'{op}{v[0]:.3f},{v[1]:.3f}')
        elif op=='Q':out.append(f'Q{v[0]:.3f},{v[1]:.3f} {v[2]:.3f},{v[3]:.3f}')
        else:out.append(f'C{v[0]:.3f},{v[1]:.3f} {v[2]:.3f},{v[3]:.3f} {v[4]:.3f},{v[5]:.3f}')
    return ''.join(out)
def face_xml(prims):
    """A face frame's shapes as vector paths (tools/buddy_expressions.py makes the shapes)."""
    s=''
    for q in prims:
        if q[0]=='o':s+=oval(q[1],q[2],q[3],q[4],hexc(q[5]))
        elif q[0]=='os':x,y,rx,ry=q[1:5];s+=path(f'M{x-rx:.3f},{y:.3f}a{rx:.3f},{ry:.3f} 0,1 0,{2*rx:.3f},0a{rx:.3f},{ry:.3f} 0,1 0,{-2*rx:.3f},0',stroke=hexc(q[5]),width=f'{q[6]:g}')
        elif q[0]=='f':s+=path(cmds_d(q[1]),hexc(q[2]))
        else:s+=path(cmds_d(q[1]),stroke=hexc(q[2]),width=f'{q[3]:g}')
    return s
def expression(layout,key,f):
    """Widget frame [f] (of 24) of face [key] for the 'wide' or 'moon' eye layout."""
    return face_xml(BX.frame(key,dict(BX.LAYOUTS)[layout],f/EXPR_FRAMES))
OPS={'M':0,'L':1,'Q':2,'C':3,'Z':4};KINDS_BIN={'o':0,'os':1,'f':2,'s':3}
def faces_bin():
    """faces.bin: every face sampled APP_KEYS times per loop for both eye layouts (big-endian).
    'BXF1', keys, faces; per face: key (UTF), then per layout and sample: shape count, then per shape
    its kind (0 oval, 1 oval outline, 2 filled path, 3 line), ARGB colour, [line width x100],
    and an oval's x, y, rx, ry x100, or a path's command count and each command (0 M, 1 L, 2 Q,
    3 C, 4 Z) with its points x100."""
    q=lambda v:struct.pack('>h',int(round(v*100)))
    out=bytearray(b'BXF1')+struct.pack('>hh',BX.APP_KEYS,len(BX.ORDER))
    for key in BX.ORDER:
        kb=key.encode();out+=struct.pack('>H',len(kb))+kb
        for _,lay in BX.LAYOUTS:
            for k in range(BX.APP_KEYS):
                prims=BX.frame(key,lay,k/BX.APP_KEYS);out+=struct.pack('>B',len(prims))
                for pr in prims:
                    kind=KINDS_BIN[pr[0]];out+=struct.pack('>B',kind)
                    if kind<2:
                        out+=struct.pack('>I',pr[5]&0xFFFFFFFF)
                        if kind==1:out+=q(pr[6])
                        for v in pr[1:5]:out+=q(v)
                    else:
                        out+=struct.pack('>I',pr[2]&0xFFFFFFFF)
                        if kind==3:out+=q(pr[3])
                        out+=struct.pack('>B',len(pr[1]))
                        for c in pr[1]:
                            out+=struct.pack('>B',OPS[c[0]])
                            for v in c[1:]:out+=q(v)
    return bytes(out)
def fx(k,f,ground=False):
    t=f/FRAMES;s=''
    if k in ['rain','storm','snow']:
        for i in range(6):
            x=23+i*10;q=(t*(1 if i%3 else 2)+i/6)%1
            drift=sin(q*2*pi+i)*2.2 if k=='snow' else (q-.5)*(1+i%3)
            if ground:
                age=(q-.82)/.18
                if k=='snow':s+=oval(x,92,1.7,1,'#99EAF8FF')
                elif 0<=age<=1:
                    col=f'#{int((1-age)*180):02X}96DFFF'
                    s+=path(f'M{x-6*age:.3f},91a{max(.01,6*age):.3f},{max(.01,2*age):.3f} 0,1 0,{12*age:.3f},0',stroke=col,width=.8)
                    for sign in [-1,1]:s+=oval(x+sign*age*5,91-sin(age*pi)*4,.65,.65,col)
            elif q<.82:
                y=69+q/.82*22
                s+=oval(x+drift,y,1.1+i%2*.35,1.1+i%2*.35,'#F2EAF8FF') if k=='snow' else path(f'M{x+1+drift:.3f},{y:.3f}L{x+drift:.3f},{y+2.5+i%3*.5:.3f}',stroke=['#C5A9E8FF','#E0BDEEFF','#A1A9E8FF'][i%3],width=1.1+i%3*.25)
    elif not ground and k!='unknown':
        for i,(x,y) in enumerate([(76,23),(20,60),(79,74)]):
            a=int(75+140*(.5+.5*sin((t+i/3)*2*pi)));col=f'#{a:02X}FFF4CC' if k in ['sun','moon'] else f'#{a:02X}D9F5FF';r=1.1+.6*sin((t+i/3)*2*pi)
            s+=path(f'M{x-r:.3f},{y}L{x+r:.3f},{y}M{x},{y-r:.3f}L{x},{y+r:.3f}',stroke=col,width=.9)
        if k in ['cloud','mist']:s+=path(f'M{22+8*sin(t*2*pi):.3f},79Q45,75 69,79',stroke='#70C4E6F9',width=1)
    return s
def write(name,s,w=100,h=100,offset=None):
    if not s:s=path('M0,0L0.01,0.01')
    if offset:s=f'<group android:translateX="{-offset[0]}" android:translateY="{-offset[1]}">{s}</group>'
    (DRAW/(name+'.xml')).write_text(f'<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt" android:width="{w}dp" android:height="{h}dp" android:viewportWidth="{w}" android:viewportHeight="{h}">{s}</vector>\n')
def faces_kt():
    """BuddyFace (every moving face, in faces.bin order) and the widget frames of each."""
    up=lambda k:k.upper()
    o=['package io.atmos.weather.widgets','','import io.atmos.weather.R','',
       '/** Generated by tools/generate_buddy_vectors.py from tools/buddy_expressions.py (r139): the Q buddy\'s moving faces. */',
       'enum class BuddyFace(val label: String) {']
    o.append(',\n'.join(f'    {up(k)}("{BX.FACES[k][0]}")' for k in BX.ORDER)+';')
    o+=['}','','internal object BuddyFaceFrames {',f'    const val FRAMES = {EXPR_FRAMES}',
        f'    private val cache = arrayOfNulls<IntArray>({len(BX.ORDER)*2})',
        '    fun frames(face: Int, moon: Boolean): IntArray { val k = face * 2 + (if (moon) 1 else 0); return cache[k] ?: build(k).also { cache[k] = it } }',
        '    private fun build(k: Int): IntArray = when (k) {']
    for i,k in enumerate(BX.ORDER):
        for j,(layout,_) in enumerate(BX.LAYOUTS):o.append(f'        {i*2+j} -> f{i*2+j}()')
    o+=['        else -> IntArray(0)','    }']
    for i,k in enumerate(BX.ORDER):
        for j,(layout,_) in enumerate(BX.LAYOUTS):
            o.append(f'    private fun f{i*2+j}() = intArrayOf('+', '.join(f'R.drawable.buddy_vector_face_{k}_{layout}_{f:02}' for f in range(EXPR_FRAMES))+')')
    o.append('}')
    (ROOT/'app/src/main/java/io/atmos/weather/widgets/BuddyFaces.kt').write_text('\n'.join(o)+'\n')
def main():
    for k in KINDS:
        for day in [True,False]:
            n=f'{k}_{"day" if day else "night"}';write('buddy_vector_body_'+n,body(k,day));write('buddy_vector_still_'+n,body(k,day)+eyes(k,0)+fx(k,5)+fx(k,10,True))
        for f in range(FRAMES):
            n=f'{k}_{f:02}';wet=k in ['rain','storm','snow'];write('buddy_vector_fx_'+n,fx(k,f),100,34,(0,64)) if wet else write('buddy_vector_fx_'+n,fx(k,f))
            if wet:write('buddy_vector_ground_'+n,fx(k,f,True),100,10,(0,86))
    for face in ['sun','moon','cloud']:
        for v in range(VARIANTS):
            for f in range(EYE_FRAMES):write(f'buddy_vector_eye_{face}_{v}_{f:02}',eyes(face,f,v),47,28,(28,34 if face=='sun' else 36 if face=='moon' else 42))
    for old in DRAW.glob('buddy_vector_expr_*.xml'):old.unlink()
    for old in DRAW.glob('buddy_vector_face_*.xml'):old.unlink()
    for layout,lay in BX.LAYOUTS:
        bx=BX.box(lay)
        for key in BX.ORDER:
            for f in range(EXPR_FRAMES):write(f'buddy_vector_face_{key}_{layout}_{f:02}',expression(layout,key,f),bx[2],bx[3],(bx[0],bx[1]))
    assets=ROOT/'app/src/main/assets/buddy';assets.mkdir(parents=True,exist_ok=True);(assets/'faces.bin').write_bytes(faces_bin())
    faces_kt()
    out=['package io.atmos.weather.widgets','import io.atmos.weather.R','internal object BuddyVectorResources {']
    def arr(n,vals):out.append(f'    val {n}=intArrayOf('+','.join('R.drawable.'+v for v in vals)+')')
    for k in KINDS:
        for pre in ['body','still']:arr(pre+'_'+k,[f'buddy_vector_{pre}_{k}_{d}' for d in ['day','night']])
        arr('fx_'+k,[f'buddy_vector_fx_{k}_{f:02}' for f in range(FRAMES)])
        if k in ['rain','storm','snow']:arr('ground_'+k,[f'buddy_vector_ground_{k}_{f:02}' for f in range(FRAMES)])
    for face in ['sun','moon','cloud']:
        for v in range(VARIANTS):arr(f'eye_{face}_{v}',[f'buddy_vector_eye_{face}_{v}_{f:02}' for f in range(EYE_FRAMES)])
    for fun,pre,day,wet in [('body','body',True,False),('still','still',True,False),('effects','fx',False,False),('ground','ground',False,True)]:
        out.append(f'    fun {fun}(kind:WeatherBuddyArt.Kind'+(',day:Boolean' if day else '')+')=when(kind) {')
        for k in (['rain','storm','snow'] if wet else KINDS):out.append(f'        WeatherBuddyArt.Kind.{k.upper()}->{pre}_{k}'+('[if(day)0 else 1]' if day else ''))
        if wet:out.append('        else->intArrayOf()')
        out.append('    }')
    out+=['    fun eyes(kind:WeatherBuddyArt.Kind,variant:Int):IntArray {',f'        val v=Math.floorMod(variant,{VARIANTS})','        return when(kind) {']
    for k in ['sun','moon']:out.append(f'            WeatherBuddyArt.Kind.{k.upper()}->arrayOf('+','.join(f'eye_{k}_{v}' for v in range(VARIANTS))+')[v]')
    out += ['            else->arrayOf('+','.join(f'eye_cloud_{v}' for v in range(VARIANTS))+')[v]','        }','    }']
    out += ['    /** r139: the widget frames of a moving face (24, one loop); null for an unknown sky, which has no eyes. */',
            '    fun face(kind:WeatherBuddyArt.Kind,face:BuddyFace):IntArray? =',
            '        if(kind==WeatherBuddyArt.Kind.UNKNOWN)null else BuddyFaceFrames.frames(face.ordinal,kind==WeatherBuddyArt.Kind.MOON)','}']
    (ROOT/'app/src/main/java/io/atmos/weather/widgets/BuddyVectorResources.kt').write_text('\n'.join(out)+'\n')
    print('Native vector resources:',len(list(DRAW.glob('buddy_vector_*.xml'))))
if __name__=='__main__':main()
