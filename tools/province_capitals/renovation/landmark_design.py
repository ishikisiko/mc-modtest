"""地标像素材质。通用石、木、金属连续铺纹，整件纹样按原址局部坐标投影。"""
import numpy as np
from PIL import Image

# 跨格图层：材质族、投影法轴、可见平面的左下与右上格、图集左上像素。
# 0 法轴取 (y,z)，2 法轴取 (x,y)；两面共用一个刻纹坐标系。
PANELS = {
    'donghuang': [(13,2,(-7,3,7,39),(0,352))],
    'lingyue': [(14,2,(-16,7,17,40),(240,352))],
    'ximo': [(4,2,(-16,12,9,23),(784,352)), (4,0,(12,-11,23,12),(1200,352))],
    'zhongzhou': [(10,2,(-6,17,7,30),(1392,352)), (10,0,(17,-6,30,7),(1616,352))],
    'nanjiang': [(4,2,(-4,3,2,11),(1840,352))],
}


def noise(rng, shape, scale):
    """双线性周期噪声，保证三格材质的首尾相接。"""
    h,w = shape
    ny,nx = (max(2,round(length/step)) for length,step in zip(shape,scale))
    data = rng.random((ny,nx))-.5
    y = np.arange(h)[:,None]*ny/h
    x = np.arange(w)[None,:]*nx/w
    u,v = x.astype(int),y.astype(int)
    s,t = (u+1)%nx,(v+1)%ny
    return ((data[v,u]*(1-x%1)+data[v,s]*(x%1))*(1-y%1)
            + (data[t,u]*(1-x%1)+data[t,s]*(x%1))*(y%1))


def material(color, family, rng):
    shape = (48,48)
    y,x = np.indices(shape)
    grain = noise(rng,shape,(1,1))
    mid = noise(rng,shape,(4,4))
    field = noise(rng,shape,(19,19))
    grit = .095*grain+.12*mid+.14*field
    tint = np.zeros((*shape,3))
    if family in (1,12):
        seam = np.sin(2*np.pi*(5*y+x)/48+field*4+mid)
        grit += .046*seam+.044*(seam>.86)
    elif family in (2,3,13):
        grit += .084*noise(rng,shape,(1,7))
        tarnish = np.clip((field+.4*mid-.12)*4,0,1)
        tint += tarnish[:,:,None]*np.array([-17,6,8] if family==2 else [-4,9,6])
    elif family in (4,14):
        vein = np.abs(np.sin(2*np.pi*(x+y)/48+field*1.65+.6*mid))
        grit = .04*grain+.085*mid+.17*field+.065*(vein<.075)
    elif family == 5:
        flow = np.sin(2*np.pi*(3*y+x)/48+3*field)
        grit += .08*flow+.12*(flow>.96)+.1*field
    elif family == 6:
        grit *= .55
    elif family == 7:
        grit += .34*noise(rng,shape,(23,4))+.21*noise(rng,shape,(8,2))
    elif family == 8:
        grit += .21*mid+.12*field+.18*noise(rng,shape,(3,4))
        tint += np.clip(mid+field,-.4,.4)[:,:,None]*[38,48,16]
    elif family == 10:
        tint += np.clip(field+mid*.6,0,.5)[:,:,None]*[29,59,77]
        tint[grain>.461] = (180,164,142)
    return np.clip(color*(1+grit[:,:,None])+tint,0,255).astype('u1')


def star_map(color,x,y,z):
    y = y-23.7
    latitude = .514496*x+.857493*y
    longitude = np.arctan2(z,.857493*x-.514496*y)
    lines = np.minimum(abs((longitude*1.90986+.5)%1-.5),abs((latitude*.369+.5)%1-.5)) < .012
    points = [(-4.37,1.23),(-2.42,2.08),(-1.02,1.95),(.19,.26),(2.56,.69),
              (3.26,-1.24),(.83,-1.44),(.19,.26)]
    bright = color[:,:,0] > 160
    color[lines] = color[lines]*.61+np.array([237,184,97])*.39
    for (a,b),(c,d) in zip(points,points[1:]):
        t = np.clip(((x-a)*(c-a)+(y-b)*(d-b))/((c-a)**2+(d-b)**2),0,1)
        color[np.hypot(x-a-t*(c-a),y-b-t*(d-b))<.068] = (232,199,128)
    color[bright] = (254,224,145)


def ewer(color,x,y,z):
    x = x+3.5
    d = abs((np.arctan2(z,x)*1.273239545+.5)%1-.5)*2
    vertical = abs(y-15.9)
    rhomb = np.hypot(d*4.62,vertical*.44)
    lines = np.minimum(abs(rhomb-.91)*1.01,abs(d-.026)*4.24+np.maximum(0,17.92-y))
    front = (np.hypot(x,z)<11.8) & (y>12.6) & (y<21.3)
    color[front & (d<.33) & (lines<.186)] = (74,92,61)
    color[front & (d<.33) & (lines<.107)] = (232,183,94)
    color[front & (np.hypot(d*6.7,vertical*.37)<.322)] = (240,227,179)


def carve(region, color, x, y, z, engraving, rng):
    shape = color.shape[:2]
    large = noise(rng,shape,(23,23))
    cloud = noise(rng,shape,(77,77))
    if region == 'ximo':
        ewer(color,x,y,z)
    elif region == 'zhongzhou':
        star_map(color,x,y,z)
    elif region == 'nanjiang':
        u = x+1.35-.14*(y-7.52)
        color[(abs(((y-abs(u)*.71)*.68)%1-.5)<.043) & (abs(u)<1.6)
              & (y>3.9) & (y<10.6) & (z<3.1)] = (214,219,138)
    else:
        mark = engraving[(y*16).astype(int),((x+32)*16).astype(int)]
        if region == 'lingyue':
            r = np.hypot(x,y-23.5)
            seam = abs(np.sin(.27*x+.64*y+.53*np.cos(.47*y)+.39*cloud+.082*large))
            grain = .17*cloud+.11*noise(rng,shape,(31,37))+.06*large+.055*np.sin(y*.53+x*.37+3.1*cloud)
            color += grain[:,:,None]*[224,235,199]
            color[(seam<.07) & (cloud>-.12)] += [22,20,17]
            color[(abs(r-14.90)<.074) | (abs(r-7.68)<.062)] = (204,186,120)
            color[(abs(r-15.72)<.051) | (abs(r-6.65)<.048)] = (74,140,115)
            color[mark>24] = color[mark>24]*.44+np.array([23,64,49])*.56
            color[mark>127] = (74,121,94)
            color[mark>211] = (226,211,148)
        else:
            q = x+4-(y-5.5)*.155
            width = 4.16+np.clip((y-9.3)*.04,0,1.26)
            sheen = .945+.11*(q>=0)+.067*np.sin(.42*y+.71*q)+.046*cloud
            color *= sheen[:,:,None]
            color[abs(abs(q)-width*.713)<.045] = (34,70,74)
            color[mark>24] = color[mark>24]*.34+np.array([20,42,45])*.66
            color[mark>127] = (186,167,121)
            color[mark>211] = (231,196,123)
    color *= (1+.064*noise(rng,shape,(1,1))+.073*large)[:,:,None]


class Atlas:
    size = (2048,1024)

    def __init__(self, index):
        self.pixels = np.zeros((self.size[1],self.size[0],3),dtype='u1')
        self.tiles = {}
        self.raw = []
        self.panels = {}
        self.rng = np.random.default_rng(1047)
        palette = list(index['palette'].values())
        self.family = np.array([0]+[family for _,family in palette])
        self.colors = np.array([[0,0,0]]+[list(bytes.fromhex(rgb)) for rgb,_ in palette],float)
        for i,(rgb,family) in enumerate(palette+[(raw,role) for role,raw in enumerate(index['raw'],1)]):
            a,b = i%36*56,i//36*56
            if b+56 > 352:
                raise ValueError('州城地标通用材质超出图集')
            tile = material(np.array(list(bytes.fromhex(rgb))),family,self.rng)
            self.pixels[b:b+56,a:a+56] = np.pad(tile,((4,4),(4,4),(0,0)),mode='wrap')
            if i < len(palette):
                self.tiles[i+1] = a+4,b+4
            else:
                self.raw.append((a+4,b+4))

    def decorate(self, region, world, start, archive):
        self.panels.clear()
        engraving = None
        if region+'.engraving' in archive.namelist():
            engraving = np.frombuffer(archive.read(region+'.engraving'),'u1').reshape(1024,1024)
        for family,axis,(a,b,c,d),(u,v) in PANELS.get(region,()):
            first,second = ((1,2),(0,2),(0,1))[axis]
            plane = np.moveaxis(world,axis,0)[:,(a-start[first])*4:(c-start[first])*4,
                                              (b-start[second])*4:(d-start[second])*4]
            selection = self.family[plane] == family
            surface = selection.argmax(axis=0)
            mat = np.take_along_axis(plane,surface[None,:,:],axis=0)[0]
            # 正反两面共用图案，投影深度取实际四分之一格外皮。
            pixels = mat.T.repeat(4,0).repeat(4,1)
            color = self.colors[pixels]
            depth = surface.T.repeat(4,0).repeat(4,1)
            yy,xx = np.indices(depth.shape)
            coords = [None]*3
            coords[first],coords[second] = a+(xx+.5)/16,b+(yy+.5)/16
            coords[axis] = start[axis]+(depth+.5)/4
            x,y,z = coords
            carve(region,color,x-.5,y,z-.5,engraving,self.rng)
            block = np.pad(np.clip(color,0,255).astype('u1'),((8,8),(8,8),(0,0)),mode='edge')
            self.pixels[v:v+block.shape[0],u:u+block.shape[1]] = block
            self.panels[family,axis] = (a,b,c,d,u+8,v+8)
        if engraving is None:
            return []
        # 旧有的剑纹、剑心、内外玉弦与云纹动画，改用同一组雕面坐标。
        yy,xx = np.indices(engraving.shape)
        x,y = (xx+.5)/16-32,(yy+.5)/16
        if region == 'donghuang':
            gem = np.clip(1-np.hypot((x-2.47)/1.65,(y-41.15)/1.78),0,1)**.55
            layers = [engraving,255*gem]
        else:
            r = np.hypot(x,y-23.5)
            layers = [255*np.exp(-((r-7.68)/.165)**2),engraving,255*np.exp(-((r-14.90)/.14)**2)]
        images = []
        self.layers = np.zeros((64,64),'u1')
        for i,alpha in enumerate(layers):
            rgba = np.full((1024,1024,4),255,'u1')
            rgba[:,:,3] = alpha
            images.append(Image.fromarray(rgba))
            self.layers |= ((alpha.reshape(64,16,64,16)>7).any(axis=(1,3)).astype('u1') << i)
        return images

    def glow(self,x,y):
        return int(self.layers[y,31+x] | self.layers[y,32+x])

    def uv(self,material,axis,position):
        first,second = ((1,2),(0,2),(0,1))[axis]
        i,j = position[first],position[second]
        panel = self.panels.get((self.family[material],axis))
        if panel:
            a,b,c,d,u,v = panel
            if a <= i < c and b <= j < d:
                return u+16*(i-a),v+16*(j-b)
        u,v = self.tiles[material]
        return u+i%3*16,v+j%3*16

    def image(self):
        return Image.fromarray(self.pixels)
