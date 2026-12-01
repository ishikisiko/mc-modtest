"""Nearest-neighbor forged pixel materials and a UV atlas shared by the models."""
from __future__ import annotations

from random import Random
from zlib import crc32
from PIL import Image, ImageDraw
from .designs import GLYPHS

def rgb(color):
    return tuple(bytes.fromhex(color))

def mix(a,b,t):
    return tuple(round(x+(y-x)*t) for x,y in zip(a,b))

def shifted(c,gain):
    return tuple(max(0,min(255,round(v*gain))) for v in c)

def textures(family, design):
    alloy,edge,shadow,brass,stone,wood,wrap=map(rgb,design.colors)
    rand=Random(crc32(family.encode()))
    colors = {
        "metal": (alloy,mix(alloy,edge,.42),mix(alloy,shadow,.63)),
        "edge": (edge,mix(edge,(252,245,223),.35),mix(edge,alloy,.47)),
        "dark": (shadow,mix(shadow,alloy,.33),shifted(shadow,.73)),
        "trim": (brass,mix(brass,edge,.43),mix(brass,shadow,.58)),
        "gem": (stone,mix(stone,edge,.37),mix(stone,shadow,.41)),
        "wood": (wood,mix(wood,brass,.31),shifted(wood,.68)),
        "wrap": (wrap,mix(wrap,edge,.19),shifted(wrap,.73)),
    }
    w,h=24,48
    result={}
    for slot,(main,lit,dark) in colors.items():
        img=Image.new("RGB",(w,h),main)
        px=img.load()
        offsets=[rand.choice((-.11,-.03,0,.032,.07)) for _ in range(w)]
        for y in range(h):
            for x in range(w):
                p=offsets[x] if slot in ("wood","metal","edge") else 0
                p+=rand.choice((-.06,-.03,0,0,.025,.065))
                if slot=="edge":
                    p+=.09 if x<4 or x>21 else (-.04 if x<6 or x>18 else 0)
                if slot=="wrap":
                    p+= -.22 if (y+(x//7))%9<2 else (.12 if (y+(x//7))%9==2 else 0)
                px[x,y] = shifted(main,1+p)
        draw=ImageDraw.Draw(img)
        if slot not in ("wrap",):
            for _ in range(26):
                x=rand.randrange(1,w-2)
                y=rand.randrange(1,h-4)
                shade=mix(main,lit if rand.random()<.51 else dark,rand.choice((.32,.5,.68)))
                l=rand.choice((1,2,4,7) if slot in ("metal","wood","edge") else (1,2,3))
                if slot in ("trim","dark"):
                    draw.line((x,y,min(x+l,w-1),y), fill=shade)
                else:
                    draw.line((x,y,x,min(y+l,h-1)), fill=shade)
        if slot=="metal":
            if design.glyph=="stars":
                for _ in range(17):
                    x,y=rand.randrange(1,w-1),rand.randrange(1,h-1)
                    px[x,y]=mix(alloy,stone,rand.choice((.29,.46,.76)))
            if design.glyph in ("window","balance","citadel","sprout"):
                for j in range(0,6):
                    x,y=rand.randrange(1,w-4),rand.randrange(2,h-4)
                    draw.line((x,y,x+3,y),fill=mix(alloy,brass,.39))
                    draw.line((x+3,y,x+3,y+2),fill=mix(alloy,shadow,.46))
            if design.glyph in ("prism","thunder","crescent","void"):
                color=mix(alloy,edge,.23)
                draw.line([(4,40),(4,30),(8,26),(8,15),(12,12),(12,7)],fill=color,width=1)
                draw.line([(16,46),(16,34),(19,31),(19,15)],fill=mix(alloy,shadow,.42),width=1)
        if slot=="gem":
            colorspan=("#f4c0a6","#b5b5e4","#acd5af","#badcde","#f1d792")
            for y in range(h):
                tint=rgb(colorspan[(y//7)%5][1:]) if design.glyph=="prism" else stone
                for x in range(w):
                    width=8 if design.glyph=="dawn" else 5
                    bright=.37 if abs(x-w/2+(y%7)//3)<width else .12
                    px[x,y]=mix(mix(dark,tint,.64),lit,bright+(y%3)*.04)
        result[f"{family}/{slot}"]=img.convert("RGBA")

    glyph=GLYPHS[design.glyph]
    stamp=Image.new("RGBA",(18,18))
    draw=ImageDraw.Draw(stamp)
    for y, row in enumerate(glyph):
        for x,code in enumerate(row):
            if code=="#":
                xo,yo=x*2+2,y*2+2
                tint=mix(stone,edge,.17)
                draw.rectangle((xo,yo,xo+1,yo+1),fill=tint+(255,))
                if (x+y)%3==1:
                    draw.point((xo,yo),fill=mix(tint,(255,239,197),.37)+(255,))
    result[f"{family}/stamp"]=stamp
    return result
