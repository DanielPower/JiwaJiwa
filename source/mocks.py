exec(open('mock.py').read())
def sp(v,k): return v*k
# 1. reader start, recommended
for k,name in ((1,'1.0'),(2,'2.0')):
    im=shot(f'next-reader-{name}.png'); d=ImageDraw.Draw(im)
    top,bot=(64,224) if k==1 else (80,304)
    d.rectangle([0,dp(top),im.width,dp(bot)-1],fill=RAISED)
    desc="On the train into Tokyo, Yuki texts, and Alex can't stop looking out the window."
    if k==1:
        put(im,scene('train',150,100),24,top+10)
        text(d,(186,top+12),desc,F(14),INK,width=201,size=14,lh=1.5)
        text(d,(24,top+118),"Red words are new. Tap a word to look it up; hold to translate the line.",F(12.5),SOFT,width=363,size=12.5,lh=1.45)
    else:
        put(im,scene('train',165,110),123,top+10)
        text(d,(24,top+128),desc,F(20),INK,width=363,size=20,lh=1.35)
    save(im,f'reader-start-{name}')
# 1b. reader alternative: image only, full pane width banner (cropped 2:1 band), description replaces nothing
im=shot('next-reader-1.0.png'); d=ImageDraw.Draw(im); d.rectangle([0,dp(64),im.width,dp(224)-1],fill=RAISED)
sc=scene('train',363,242).crop((0,dp(41),dp(363),dp(41+136)))
put(im,sc,24,76); save(im,'reader-start-alt-1.0')
# 2. end page
for k,name in ((1,'1.0'),(2,'2.0')):
    im=shot(f'ch1-end-{name}.png'); d=ImageDraw.Draw(im)
    top,bot=(64,224) if k==1 else (80,304)
    d.rectangle([0,dp(top),im.width,dp(bot)-1],fill=RAISED)
    desc="The plane is down, and Alex's phone buzzes: Yuki wants to know if he's here."
    if k==1:
        put(im,scene('landed',150,100),24,top+14)
        d.text((dp(186),dp(top+14)),"NEXT",font=F(11),fill=SOFT)
        d.text((dp(186),dp(top+30)),"Landed?",font=F(16,True),fill=INK)
        text(d,(186,top+56),desc,F(13),INK,width=201,size=13,lh=1.45)
    else:
        put(im,scene('landed',150,100),24,top+12)
        d.text((dp(186),dp(top+16)),"NEXT",font=F(18),fill=SOFT)
        d.text((dp(186),dp(top+44)),"Landed?",font=F(24,True),fill=INK)
        text(d,(24,top+122),desc,F(19),INK,width=363,size=19,lh=1.35)
    save(im,f'end-page-{name}')
# 3. Home card with thumbnail, 1.0
def home_card(alt=False):
    im=shot('home-first-1.0.png'); top,bot=100,228
    if alt: grow=136
    else: grow=40
    below=im.crop((0,dp(bot+3),im.width,im.height))
    im.paste(PAPER,(0,dp(top-4),im.width,im.height)); im.paste(below,(0,dp(bot+3+grow)))
    d=ImageDraw.Draw(im); h=bot-top+grow
    d.rounded_rectangle([dp(24),dp(top),dp(387),dp(top+h-2)],radius=dp(4),fill=RAISED,outline=OUTV,width=3)
    x=40; y=top+16
    if alt:
        sc=scene('arrival',363,182).crop((0,0,dp(361),dp(120)))
        im.paste(sc,(dp(25),dp(top+1))); y=top+136; tw=270
    else:
        put(im,scene('arrival',72,72),40,top+18); x=124; tw=190
    d.text((dp(x),dp(y)),"S T A R T   H E R E",font=F(11,True),fill=VERM)
    d.text((dp(x),dp(y+18)),"I'm here",font=F(17,True),fill=INK)
    d.text((dp(x),dp(y+44)),"Arrival · 2 new words",font=F(13),fill=SOFT)
    text(d,(x,y+66),"Alex has just landed in Japan for a year. A room in a Tokyo share house is waiting.",F(13),INK,width=tw,size=13,lh=1.4)
    by=top+h/2-22 if not alt else y+10
    d.rounded_rectangle([dp(327),dp(by),dp(371),dp(by+44)],radius=dp(3),fill=INK)
    d.line([dp(339),dp(by+22),dp(359),dp(by+22)],fill=RAISED,width=5); d.line([dp(352),dp(by+15),dp(359),dp(by+22),dp(352),dp(by+29)],fill=RAISED,width=5)
    return im
save(home_card(),'home-1.0'); save(home_card(True),'home-alt-1.0')
# 4. story page, 1.0
im=shot('story-arrival-1.0.png')
rows=[245,313,382,450,518,586,654,722,790]
# shift row text right 56dp
strip=im.crop((dp(64),dp(215),dp(290),dp(APP_H)))
d=ImageDraw.Draw(im)
for y0 in range(215,APP_H):
    pass
im.paste(strip,(dp(120),dp(215)))
# clear the gap and redraw backgrounds
for i,c in enumerate(rows):
    bg=RAISED if i==3 else PAPER
    d.rectangle([dp(62),dp(c-30),dp(121),dp(c+30)],fill=bg)
    if i<4: put(im,scene(['landed','landed','arrival','train'][i] if i!=0 else 'arrival',48,48),64,c-24)
    else: d.rounded_rectangle([dp(64),dp(c-24),dp(112),dp(c+24)],radius=dp(4),fill=SV)
# repaint the left-shifted strip area left of 118 where strip left part was
# description band under current row
cut=482
below=im.crop((0,dp(cut),im.width,im.height)); im.paste(below,(0,dp(cut+38))); d=ImageDraw.Draw(im)
d.rectangle([dp(24),dp(cut),dp(387),dp(cut+38)],fill=RAISED)
text(d,(118,cut-4),"On the train into Tokyo, Alex can't stop looking out the window.",F(13),INK,width=222,size=13,lh=1.4)
# banner after title
cut=56
below=im.crop((0,dp(cut),im.width,im.height)); im.paste(below,(0,dp(cut+194)))
d=ImageDraw.Draw(im); d.rectangle([0,dp(cut),im.width,dp(cut+194)],fill=PAPER)
put(im,scene('arrival',363,182),24,cut+4)
save(im,'story-page-1.0')
# 5. Read tab card cover
im=shot('read-1.0.png'); put(im,scene('arrival',56,56),315,212); save(im,'read-card-1.0')
im=shot('lv-read-1.0.png'); put(im,scene('arrival',56,56),315,118)
put(im,scene('landed',56,56),315,296); put(im,scene('train',56,56),315,457); save(im,'read-cards-level-1.0')
