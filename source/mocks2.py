# Honest 2.0 mockups: body text at the size the app draws it at 2.0 (measured
# from the premise in ch1-reader-2.0: about 26 dp type on a 33 dp line).
exec(open('mock.py').read())
B2=27; L2=33
DESC="On the train into Tokyo, Yuki texts again, so Alex watches the mountains and fields go by."
assert len(DESC)==90, len(DESC)
# reader start, 2.0: no image; the description alone, full width, 4 lines
im=shot('next-reader-2.0.png'); d=ImageDraw.Draw(im)
top,bot=80,304
d.rectangle([0,dp(top),im.width,dp(bot)-1],fill=RAISED)
lines=wrap(d,DESC,F(B2),363); print('reader lines',len(lines))
y=top+(bot-top-len(lines)*L2)/2
for l in lines:
    d.text((dp(24),dp(y)),l,font=F(B2),fill=INK); y+=L2
save(im,'reader-start-2.0')
# end page, 2.0: no image; Next, the title, the description
im=shot('ch1-end-2.0.png'); d=ImageDraw.Draw(im)
d.rectangle([0,dp(top),im.width,dp(bot)-1],fill=RAISED)
D2="The plane is down, and someone at the house texts to ask if Alex can find it."
y=top+14
d.text((dp(24),dp(y)),"NEXT",font=F(18),fill=SOFT); y+=28
d.text((dp(24),dp(y)),"Landed?",font=F(28,True),fill=INK); y+=42
for l in wrap(d,D2,F(B2),363):
    d.text((dp(24),dp(y)),l,font=F(B2),fill=INK); y+=L2
print('end bottom',y,'of',bot)
save(im,'end-page-2.0')
# story page, 2.0: no banner, no row images; opened scrolled to the current row,
# whose description shows under its preview.
src=shot('story-arrival-2.0.png')
im=Image.new('RGB',src.size,PAPER); d=ImageDraw.Draw(im)
rows=src.crop((0,dp(528),src.width,dp(838)))   # rows 2, 3 and 4's title and preview
im.paste(rows,(0,dp(24)))
y=24+310
d.rectangle([dp(24),dp(24+210),dp(387),dp(858)],fill=RAISED)
im.paste(src.crop((0,dp(738),src.width,dp(838))),(0,dp(24+210)))
y=24+310
d.text((dp(68),dp(y)),"3 new",font=F(B2*0.8),fill=VERM); y+=34
for l in wrap(d,"On the train into Tokyo, Yuki texts again, so Alex watches the mountains and fields go by.",F(B2*0.8),300):
    d.text((dp(68),dp(y)),l,font=F(B2*0.8),fill=INK); y+=L2*0.85
y+=14
d.rectangle([dp(24),dp(y),dp(387),dp(858)],fill=PAPER)
d.line([dp(24),dp(y),dp(387),dp(y)],fill=OUTV,width=3); y+=16
for n,t in ((5,'Tokyo'),(6,'That way')):
    d.text((dp(40),dp(y+16)),str(n),font=F(22),fill=SOFT)
    d.text((dp(68),dp(y)),t,font=F(26,True),fill=INK)
    d.text((dp(68),dp(y+38)),"Read chapter 4 first",font=F(21),fill=SOFT); y+=96
    d.line([dp(24),dp(y-12),dp(387),dp(y-12)],fill=OUTV,width=3)
save(im,'story-page-2.0')
