#version 150

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
in vec3 viewPoint;
in vec4 tint;
in vec2 uv;
flat in int shape;
flat in vec3 control;
out vec4 fragColor;

const float TAU = 6.2831853;

float hash(vec2 p) {
    vec3 v = fract(vec3(p.xyx) * vec3(0.1031,0.1137,0.0973));
    v += dot(v,v.yzx + 19.19);
    return fract((v.x + v.y) * v.z);
}
float noise(vec2 p) {
    vec2 q = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(hash(q),hash(q+vec2(1,0)),f.x),
               mix(hash(q+vec2(0,1)),hash(q+vec2(1,1)),f.x),f.y);
}
float line(float d, float w) {
    float aa = max(w,0.65*fwidth(d));
    return (1.0-smoothstep(0.0,aa,abs(d))) * w/aa;
}
float haze(float d, float w) {
    return exp2(-d*d/(w*w));
}

// Sprite-sized texels in local effect space. Only the ink is stepped; the mesh and
// clocks are continuous. Keep a narrow transition at the edge of a projected texel.
vec2 cells(vec2 q) {
    vec2 w = clamp(.55*fwidth(q),vec2(.001),vec2(.5));
    return floor(q)+.5+smoothstep(1.0-w,1.0+w,fract(q))-smoothstep(1.0-w,1.0+w,1.0-fract(q));
}
float ink(float distanceFromEdge) {
    return 1.0-smoothstep(-.22,.22,distanceFromEdge);
}
vec3 tileArt(int kind, int param, float phase, float clock, float erosion) {
    vec3 dye = tint.rgb;
    vec3 deep = dye*dye*vec3(.35,.27,.42);
    vec3 mid = dye*.67;
    vec3 pearl = mix(dye, vec3(1.0), .78);
    if (kind == 7) {
        int motif = param & 3;
        float R = float(param >> 2);
        vec2 p = cells(uv*R);
        float r = length(p), d = R-r;
        float grow = erosion;
        if (motif == 3) {
            // A lanceolate blade. Side veins grow out from a straight midrib.
            float v = p.y/R;
            float x = abs(p.x);
            float width = (.86-.25*v)*R*(1.0-abs(v));
            float vein = ink(abs(x-.5)-.49);
            float fork = ink(abs(mod(p.y-.72*x,4.0)-2.0)-.45);
            return ink(x-width)*ink(p.y-R*(2.0*grow-1.0))*
                (mid*(.54+.44*step(0.0,p.x)) + dye*.36*fork + pearl*.62*vein);
        }
        float inside = r-R*phase;
        float clip = ink(-d)*ink(-inside);
        float rim = ink(d-1.23);
        if (phase>0.0) rim = max(rim,ink(inside-1.23));
        if (motif == 1) {
            // Four opposed jaws close against the die. Heat leaks between the plates.
            vec2 q = abs(p);
            float x = min(q.x,q.y), y = max(q.x,q.y);
            float jaw = y-R*(.84-.44*grow);
            float bevel = ink(abs(jaw)-.73)*ink(x-.24*R);
            float rail = ink(abs(x-.24*R)-.6)*ink(-jaw);
            float rivet = ink(abs(x-.12*R)+abs(y-.80*R)-1.8);
            float split = ink(abs(x-y+1.8*floor(sin(.39*y)))-.86)*smoothstep(.75,1.0,grow);
            float tooth = ink(d-3.7)*step(0.0,cos(24.0*atan(p.x,p.y)));
            return clip*(deep*.72 + mid*(.31*ink(-jaw)+.6*tooth)
                  + dye*(rail+split) + pearl*max(.94*rim,max(bevel,rivet)));
        }
        float a=atan(p.x,p.y);
        float lanes=motif==2 ? 5.0 : (R<74.0 ? 9.0 : 15.0);
        float side=abs(fract(a*lanes/TAU+.5)-.5)*2.0;
        float v=inside/max(1.0,R*(1.0-phase));
        float span=.055+(.17+.76*grow)*sin(3.14159*clamp(v,0.0,1.0));
        float k=max(1.0,r*3.14159/lanes);
        float margin=(side-span)*k;
        float leaf=ink(margin);
        float rib=ink(side*k-.62)*ink(v-grow);
        float veins=ink(abs(fract((inside-.68*side*k)*.16)-.5)*6.0-.48);
        float bud=ink(abs(d-2.6)+side*k-1.7);
        float light=ink(abs(v-grow)*R*(1.0-phase)-.95);
        vec3 body=deep*.54+mid*leaf*(.16+.29*grow+.26*veins);
        vec3 lines=dye*(.64*ink(abs(margin)-.68)+.75*rib+.66*light*leaf);
        return clip*max(body+lines,pearl*max(.90*rim,bud));
    }
    if (kind <= 3) {
        vec3 foamPearl = mix(dye, vec3(1.0), .22);
        int raw = int(round(erosion*32767.0));
        float span = float(raw >> 7)*(TAU/255.0);
        erosion = float(raw & 127)/127.0;
        // Use finer texels on the narrow moving lip and on small warning circles.
        float density = kind==3 ? 12.0 : (kind==1 ? 12.0 : 8.0);
        float R = float(param)*(density/64.0);
        vec2 p = cells(uv*density);
        float r = length(p), d = R-r;
        float a = atan(p.x,p.y+.00001);
        float along = kind == 2 ? mod(-a+TAU,TAU) : abs(a);
        float arc = kind == 2 ? span : span*.5;
        float side = (arc-along)*r;
        float edge = span > 6.28 ? 1.0 : ink(-side);
        float grain = noise(p*.26+vec2(.07*clock,-.12*clock));
        float fleck = hash(floor(p)+17.0);
        float melt = smoothstep(.0,.15,1.0-erosion)*ink(2.5*(erosion-(.48*grain+.52*fleck))-.24);
        if (kind <= 1) {
            float enclose = edge*ink(-d);
            float rim = ink(d-1.08);
            float outline = kind == 0 ? ink(side-.85) : 0.0;
            float band = ink(abs(d-2.9)-.53);
            float front = ink(abs(d-(1.85+.78*R*(1.0-phase)))-.58);
            float teeth = abs(fract(a/TAU*(kind==0 ? 20.0 : 8.0)+.5)-.5);
            float stud = ink(abs(d-3.05)+teeth*8.0-1.7);
            float jewel = ink(abs(d-3.05)+teeth*8.0-.7);
            float current = sin(r*1.1+grain*5.1-clock*.33+a*4.0);
            float glint = smoothstep(.74,.94,current);
            vec3 fill = deep*.38 + mid*(.068+.1*glint+.06*step(.71,grain));
            vec3 pattern = mid*(.58*band+.61*stud)+dye*.54*front;
            vec3 boundary = mix(dye,pearl,.35+.6*jewel)*max(rim,outline) + pearl*.92*jewel;
            // Inset pixel chevrons point from the charge toward the rim.
            float tick = abs(fract(a/TAU*(kind==0 ? 12.0 : 4.0)+.5)-.5);
            float x = tick*(kind==0 ? 17.0 : 16.0);
            float y = d-(kind==0 ? 7.4 : 5.2);
            float arrow = ink(abs(y-x)-.63)*ink(x-2.25);
            float pip = ink(abs(y-3.45)+x-1.01);
            float stamp = (arrow+.65*pip)*(.52+.38*phase)*smoothstep(9.0,13.0,R);
            return max(max(fill,pattern),max(boundary,stamp*dye))*enclose*melt;
        }
        float width = max(.25,(1.0-phase)*R);
        float v = d/width;
        float border = ink(-d)*ink(d-width)*edge;
        if (kind == 2) {
            float u = along/max(.001,span);
            float cut = .12+.69*(1.0-u)+.15*(grain-.5);
            float wake = ink((v-cut)*width);
            float thread = ink(abs(d-1.2)-.83);
            float flakes = ink(abs((v-cut)*width)-.66)*step(.33,fleck);
            float head = ink(along*r-1.1);
            float streak = ink(abs(d-3.9-1.42*sin(6.0*a-clock*.4))-.57);
            vec3 tail = deep+mid*(.23+.43*step(.48,grain));
            vec3 blade = tail*wake + dye*(.53*streak+.48*flakes)+pearl*max(thread,head);
            return min(blade,dye*.51+pearl*.61)*border*(1.0-smoothstep(.48,1.0,u))*melt;
        }
        float crest = .37+.076*sin(11.0*a+clock*.25)+.15*(grain-.5);
        float curl = (v-crest)*width;
        float foam = ink(abs(curl)-.72);
        float echo = ink(abs(curl-2.62)-.54)*smoothstep(.32,.57,grain);
        float drops = ink(abs(curl+1.6)-.8)*step(.78,fleck);
        float chunks = ink(abs(curl-.65)-1.52)*step(.37,grain);
        vec3 froth = max(mid*.72*chunks, foamPearl*(foam+.73*echo+.60*drops));
        return (deep*.36+froth)*border*melt;
    }
    if (kind == 4) {
        // Water climbs in broad, broken columns. Each crown has an independent stepped lip.
        vec2 p = cells(uv*vec2(48,32));
        float x = p.x/48.0*TAU, y = p.y/32.0;
        float drift = x*6.0-3.4*y-.31*clock;
        float crest = .73+.16*cos(drift)+.1*sin(x*12.0+.23*clock);
        float d = (crest-y)*32.0;
        float lineA = sin(drift+.36*sin(7.0*y-clock*.55));
        float vein = ink(5.0*(abs(lineA)-.19));
        float chips = smoothstep(.55,.77,noise(vec2(floor(p.x),(p.y-clock*1.3)*.31)));
        float tip = ink(abs(d-1.2)-.76);
        float chunks = ink(-d)*(.16+.30*step(0.0,lineA)+.18*chips);
        float spark = chips*ink(abs(d+2.0)-.8);
        return ((deep*.5+mid)*chunks+pearl*(.66*vein*ink(-d)+tip+spark))*(1.0-erosion);
    }
    if (kind == 5) {
        vec2 p = cells(uv*vec2(32,8));
        float f = p.x/32.0;
        float k = p.y-4.0-.78*sin(8.0*f+clock*.36);
        float w = min(f*9.6,(1.0-f)*14.0);
        float edge = ink(abs(k)-min(2.75,w));
        float lineA = ink(abs(k-.4)-.62);
        float chip = smoothstep(.4,.56,noise(p*.46-vec2(clock*.43,0.0)));
        return (mid*(.38+.52*chip)+pearl*lineA)*edge*(1.0-erosion);
    }
    // Two visible surfaces contribute to each translucent prism.
    if (param>0) {
        if (param==3) return pearl*.66;
        return param==1 ? mid*.45 : dye*.51;
    }
    vec2 q = abs(cells(uv*15.0)-7.5);
    float l = max(q.x,q.y), s = min(q.x,q.y);
    float arms = ink(s-.5)*ink(l-5.25)*(1.0-smoothstep(2.0,5.5,l));
    float cross = ink(l+s-2.25);
    return max(arms*mix(pearl,dye,l/7.5),cross*pearl) + deep*ink(l+s-2.95);
}

void main() {
    float distanceToEye = length(viewPoint);
    float visibility = ((shape & 15)==15 ? smoothstep(.24,.96,distanceToEye) : smoothstep(1.18,2.5,distanceToEye))
            * (1.0-smoothstep(FogStart,max(FogStart+0.01,FogEnd),distanceToEye));
    float t = control.x, clock = control.y, erosion = control.z;
    if ((shape & 8) != 0) {
        vec3 rgb = tileArt(shape & 7, shape >> 4, t, clock, erosion);
        fragColor = vec4(rgb*tint.a*visibility*ColorModulator.rgb*ColorModulator.a,0.0);
        return;
    }
    float u = uv.x, v = uv.y;
    float a = TAU*u;
    float core = 0.0, mist = 0.0;
    vec2 wheel = vec2(cos(a),sin(a));
    vec2 flow = wheel*(4.0+3.0*v) + vec2(clock*.08, -clock*.12);
    float grain = .68*noise(flow) + .32*noise(3.7*flow);
    if (shape < 2) {
        // Fixed boundary and an advancing front. A sector has two visible radial limits.
        float d = v-.984;
        float edge = line(d,.014);
        float sides = shape == 0 ? line(min(u,1.0-u)*max(v,.15),.005) : 0.0;
        float radial = v-(.17+.81*t);
        float teeth = pow(max(0.0,cos(a*(shape==0?16.0:36.0))),18.0);
        float caustic = sin(v*28.0+sin(4.0*a+clock*.21)+grain*4.0-clock*.29);
        core = .75*edge + .5*sides + .49*line(radial,.014)
             + .48*teeth*line(v-.929,.039) + .25*line(v-.882,.005);
        mist = .08 + .22*haze(d,.075) + .23*haze(radial,.12)
             + (.04+.1*t)*smoothstep(.56,1.0,caustic);
    } else if (shape == 2) {
        // A tapered sweep with a fast leading edge and uneven filaments peeling away.
        float taper = smoothstep(0.0,.68,u)*(1.0-smoothstep(.87,1.0,u));
        float wave = sin(11.0*u-clock*.31)*.049 + (grain-.5)*.086;
        float d = v-(.73+wave);
        float seam = d+.13+.17*sin(4.0*u+clock*.19);
        core = (line(d,.045)+.52*line(seam,.019)+.45*line(d-.095,.014))*taper;
        mist = (.72*haze(d,.23)+.28*haze(seam,.2)+.36*haze(v-.46,.29)*grain)*taper;
    } else if (shape == 3) {
        float d = v-.54-.14*(grain-.5);
        float lace = sin(v*22.0-grain*6.0+clock*.35+sin(a*7.0));
        core = .76*line(d,.047)+.46*line(d+.18+.09*sin(a*7.0+clock*.25),.017);
        mist = haze(d,.26)*(.26+.44*grain+.46*smoothstep(.73,1.0,lace));
    } else if (shape == 4) {
        // V runs from the root to the tip of an expanding cone.
        float spiral = a*6.0 - clock*.41 - 2.8*v;
        float crown = .55+.21*cos(spiral)+.23*grain;
        float cut = 1.0-smoothstep(crown-.13,crown,v);
        float strand = sin(spiral+grain*2.7);
        core = (.74*line(strand,.21) + .32*line(v-crown+.05,.046))*cut;
        mist = (.19 + .35*grain + .41*haze(strand,.58))*cut;
    } else if (shape == 5) {
        float d = 2.0*v-1.0;
        float f = smoothstep(0.0,.52,u)*(1.0-smoothstep(.88,1.0,u));
        core = f*(line(d,.095) + .32*line(d+.27+.18*sin(8.0*u+clock*.36),.045));
        mist = f*(.64*haze(d,.31)+.4*haze(d,.68)*grain);
    } else {
        vec2 q = 2.0*uv-1.0;
        float r = length(q);
        core = (line(q.x,.042)+line(q.y,.044))*pow(max(0.0,1.0-r),2.2)+haze(r,.118);
        mist = .7*haze(r,.22)+.28*haze(r,.48);
    }
    float mask = 1.0-smoothstep(grain*.67,grain*.67+.33,erosion);
    vec3 rgb = tint.rgb*mist + mix(tint.rgb,vec3(1.0),.68)*core;
    fragColor = vec4(rgb*tint.a*visibility*mask*ColorModulator.rgb*ColorModulator.a,0.0);
}
