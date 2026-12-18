import sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter
SH='/home/daniel/orca/workspaces/jiwajiwa/dab-3/app/build/art-shots/'
OUT='/tmp/claude-1000/-home-daniel-orca-workspaces-jiwajiwa-dab-3/f47a3f60-1f84-43c2-b98c-c04bbc634e5e/scratchpad/mock/'
FD='/home/daniel/orca/workspaces/jiwajiwa/dab-3/app/src/main/res/font/'
S=3; APP_H=858
PAPER=(246,236,218); RAISED=(252,246,234); INK=(42,31,23); SOFT=(106,88,72); VERM=(181,56,28); IND=(46,91,158); OUTV=(227,211,185); SV=(236,221,196)
# art palette
A=dict(paper='#F6ECDA',cream='#FCF6EA',sand='#ECDDC4',tan='#D9C3A0',ink='#2A1F17',umber='#6A5848',
 verm='#B5381C',vermsoft='#E3A48C',indigo='#2E5B9E',indsoft='#9DB2D0',sky='#C9D5E3',ochre='#77560F',
 ochresoft='#D8BE84',verd='#356160',verdsoft='#93B1AC',pine='#3D6936',pinesoft='#A3B98F')
def F(size,bold=False): return ImageFont.truetype(FD+('zen_kaku_gothic_new_bold.ttf' if bold else 'zen_kaku_gothic_new_regular.ttf'),int(size*S))
def shot(name): 
    im=Image.open(SH+name).convert('RGB'); return im.crop((0,0,im.width,APP_H*S))
def dp(v): return int(round(v*S))
def wrap(d,text,font,width):
    words=text.split(' '); lines=[]; cur=''
    for w in words:
        t=(cur+' '+w).strip()
        if d.textlength(t,font=font)<=width*S: cur=t
        else: lines.append(cur); cur=w
    if cur: lines.append(cur)
    return lines
def text(d,xy,s,font,fill,width=None,lh=1.45,size=14):
    x,y=xy
    lines=wrap(d,s,font,width) if width else [s]
    for l in lines:
        d.text((dp(x),dp(y)),l,font=font,fill=fill); y+=size*lh
    return y
# --- placeholder illustrations (flat shapes, ink line) ---
def scene(kind,w,h):
    W,H=w*4,h*4
    im=Image.new('RGB',(W,H),A['cream']); d=ImageDraw.Draw(im); lw=max(4,W//160)
    def P(x,y): return (x*W,y*H)
    if kind=='train':  # Out the window: a train window, mountains, a phone on the sill
        d.rectangle([0,0,W,H],fill=A['sky'])
        d.polygon([P(0,.78),P(.22,.38),P(.42,.7),P(.62,.32),P(.86,.66),P(1,.5),P(1,1),P(0,1)],fill=A['verdsoft'],outline=A['ink'],width=lw)
        d.polygon([P(.55,.45),P(.62,.32),P(.69,.45)],fill=A['cream'])
        d.rectangle([0,.72*H,W,H],fill=A['pinesoft'])
        for x in (.18,.38,.58,.78): d.rectangle([P(x,.70),P(x+.07,.8)],fill=A['sand'],outline=A['ink'],width=lw)
        d.ellipse([P(.78,.1),P(.88,.24)],fill=A['vermsoft'])
        d.rectangle([0,0,W,.08*H],fill=A['tan']); d.rectangle([0,.84*H,W,H],fill=A['tan'],outline=A['ink'],width=lw)
        d.rectangle([0,0,.06*W,H],fill=A['tan']); d.rectangle([.94*W,0,W,H],fill=A['tan'])
        d.rounded_rectangle([P(.12,.62),P(.22,.86)],radius=W//80,fill=A['ink'])
        d.rounded_rectangle([P(.13,.64),P(.21,.83)],radius=W//120,fill=A['indsoft'])
    elif kind=='arrival':  # cover: suitcase, plane through tall window
        d.rectangle([0,0,W,H],fill=A['sky'])
        for x in (.25,.5,.75): d.line([P(x,0),P(x,.72)],fill=A['umber'],width=lw)
        d.polygon([P(.3,.32),P(.66,.22),P(.7,.25),P(.36,.36)],fill=A['cream'],outline=A['ink'],width=lw)
        d.polygon([P(.48,.27),P(.42,.16),P(.47,.16),P(.56,.25)],fill=A['cream'],outline=A['ink'],width=lw)
        d.rectangle([0,.72*H,W,H],fill=A['sand'])
        d.rounded_rectangle([P(.38,.48),P(.62,.9)],radius=W//60,fill=A['verm'],outline=A['ink'],width=lw)
        d.rectangle([P(.46,.4),P(.54,.48)],outline=A['ink'],width=lw)
        for x in (.44,.56): d.line([P(x,.52),P(x,.86)],fill=A['ink'],width=lw//2)
        d.rounded_rectangle([P(.66,.62),P(.8,.9)],radius=W//80,fill=A['indigo'],outline=A['ink'],width=lw)
    elif kind=='bakery':
        d.rectangle([0,0,W,H],fill=A['sky']); d.ellipse([P(-.2,.55),P(1.2,1.4)],fill=A['pinesoft'])
        d.rectangle([P(.3,.35),P(.72,.82)],fill=A['cream'],outline=A['ink'],width=lw)
        d.polygon([P(.26,.37),P(.51,.18),P(.76,.37)],fill=A['verm'],outline=A['ink'],width=lw)
        d.rectangle([P(.36,.5),P(.56,.66)],fill=A['ochresoft'],outline=A['ink'],width=lw)
        d.rectangle([P(.6,.55),P(.68,.82)],fill=A['umber'],outline=A['ink'],width=lw)
        for x in (.39,.46): d.ellipse([P(x,.57),P(x+.06,.63)],fill=A['ochre'])
        d.rectangle([P(.3,.42),P(.72,.46)],fill=A['indigo'])
    elif kind=='landed':  # phone with blank bubbles + suitcase handle, airport floor
        d.rectangle([0,0,W,H],fill=A['sand']); d.rectangle([0,.7*H,W,H],fill=A['tan'])
        d.rounded_rectangle([P(.36,.12),P(.64,.92)],radius=W//30,fill=A['ink'])
        d.rounded_rectangle([P(.38,.17),P(.62,.86)],radius=W//50,fill=A['cream'])
        d.rounded_rectangle([P(.41,.26),P(.55,.34)],radius=W//60,fill=A['indsoft'])
        d.rounded_rectangle([P(.45,.4),P(.59,.48)],radius=W//60,fill=A['vermsoft'])
        d.rounded_rectangle([P(.41,.54),P(.51,.62)],radius=W//60,fill=A['indsoft'])
        d.rounded_rectangle([P(.7,.45),P(.9,.95)],radius=W//60,fill=A['verm'],outline=A['ink'],width=lw)
        d.line([P(.8,.25),P(.8,.45)],fill=A['ink'],width=lw)
    # paper grain
    import random; r=random.Random(3); g=ImageDraw.Draw(im)
    for _ in range(W*H//60):
        x=r.randrange(W); y=r.randrange(H); c=im.getpixel((x,y)); k=r.choice((-8,8))
        g.point((x,y),fill=tuple(max(0,min(255,v+k)) for v in c))
    return im.resize((dp(w),dp(h)),Image.LANCZOS)
def put(im,sc,x,y,radius=4,border=True):
    m=Image.new('L',sc.size,0); ImageDraw.Draw(m).rounded_rectangle([0,0,sc.width-1,sc.height-1],radius=dp(radius),fill=255)
    im.paste(sc,(dp(x),dp(y)),m)
    if border: ImageDraw.Draw(im).rounded_rectangle([dp(x),dp(y),dp(x)+sc.width-1,dp(y)+sc.height-1],radius=dp(radius),outline=OUTV,width=2)
def save(im,name): im.save(OUT+name+'.png',optimize=True); print(name)
