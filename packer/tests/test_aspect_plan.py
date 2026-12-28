"""aspect rows (engine/host/aspect_plan.h): the shape rule, each kind's word, and the all-or-nothing write."""
import pathlib
import shutil
import re
import subprocess
import tempfile
import unittest
ROOT=pathlib.Path(__file__).resolve().parents[2]
class AspectPlans(unittest.TestCase):
    @unittest.skipUnless(shutil.which('glslangValidator') and shutil.which('spirv-val'), 'needs SPIR-V tools')
    def test_screen_sampling(self):
        shader = """#version 450
layout(binding=0) uniform Support {
    vec4 a, b, c;
    layout(offset=160) vec4 viewport;
    int count;
    float scale[73];
} s;
layout(binding=1) uniform sampler2D source;
layout(location=0) out vec4 color;
void main() {
    vec2 p = gl_FragCoord.xy / s.scale[0];
    ivec2 size = textureSize(source, 0);
    ivec2 q = ivec2(p * s.scale[1]) - ivec2(1);
    color = texelFetch(source, ivec2(q.x, q.y), 0) / vec4(size, 1, 1);
}
"""
        c = r'''
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include "vka_spvpatch.h"
int main(void) {
    uint32_t w[4096];
    size_t n = fread(w, 4, 4096, stdin), count = 0;
    assert(!vka_spv_screen_x(w, n, 9, 1, 1, &count));
    uint32_t *out = vka_spv_screen_x(w, n, 0, 1, 1, &count);
    assert(out && count > n);
    int inserted = 0, negative = 0;
    for (size_t i=5; i<count; i+=out[i]>>16) {
        assert(out[i]>>16);
        inserted += (out[i]&65535)==82;
        negative += (out[i]&65535)==184;
    }
    assert(inserted == 3 && negative == 1);
    fwrite(out, 4, count, stdout);
    free(out);
}
'''
        with tempfile.TemporaryDirectory() as d:
            path = pathlib.Path(d)
            vk = ROOT / 'engine/gfx/vk_android'
            subprocess.run(['glslangValidator','--stdin','-S','frag','-V','-o',path/'in.spv'],
                           input=shader, text=True, check=True)
            subprocess.run(['cc','-std=c11','-I',vk,vk/'vka_spvpatch.c','-x','c','-','-o',path/'test'],
                           input=c, text=True, check=True)
            with (path/'in.spv').open('rb') as src, (path/'out.spv').open('wb') as dst:
                subprocess.run([path/'test'],stdin=src,stdout=dst,check=True)
            subprocess.run(['spirv-val','--target-env','vulkan1.3',path/'out.spv'],check=True)

    def test_title_and_loading_layout(self):
        c = r'''
#include <assert.h>
#include "ui_layout.h"
int main(void) {
    assert(!ui_layout_for("8e9978d50bdd20b4c8395a106c27ffde"));
    assert(!screen_target_for("8e9978d50bdd20b4c8395a106c27ffde"));
    screen_target_fn target = screen_target_for("cd57b23fa4bbad65803d9788c01821ee");
    assert(target && target(1600,900) && target(1920,1080) && target(1280,720));
    assert(target(1360,765) && target(760,427) && !target(1024,1024) && !target(64,36));
    ui_layout_fn layout = ui_layout_for("cd57b23fa4bbad65803d9788c01821ee");
    assert(layout);
    float m[UI_QUAD_FLOATS] = {[16]=1, [21]=1, [27]=-989.09f, [132]=1280, [133]=720};
    ui_quad pattern = {1,0,512,512,0x49,m}, black = {1,0,8,8,0x49,m};
    assert(layout(&pattern) == UI_COVER);
    assert(layout(&black) == UI_FILL);
    m[132]=480;
    assert(layout(&black) == UI_FILL); // full-height gradient
    m[133]=8;
    assert(layout(&black) == UI_KEEP); // horizontal border
    m[132]=8; m[133]=82;
    assert(layout(&black) == UI_KEEP); // vertical border
    m[132]=472; m[133]=74;
    assert(layout(&black) == UI_KEEP); // centred save slot
    m[132]=1280; m[133]=720;
    ui_quad logo = {2,0,596,187,1,m}, text = {2,0x21fe759b8114941cULL,0,0,0,NULL};
    m[19]=436; m[23]=240;
    assert(layout(&logo) == UI_RIGHT && layout(&text) == UI_RIGHT);
    text.frame=3;
    assert(layout(&text) == UI_KEEP);
    m[19]=m[23]=0;
    ui_quad scene = {3,0,1280,720,0x3d,m};
    assert(layout(&scene) == UI_FILL);
    m[19]=100;
    assert(layout(&scene) == UI_KEEP);
    m[19]=0; scene.w=scene.h=288;
    assert(layout(&scene) == UI_KEEP);
    scene.w=1280; scene.h=720; scene.format=1;
    assert(layout(&scene) == UI_KEEP);
    ui_quad shade = {3,0x71018be49e22ab4aULL,256,512,0x49,m};
    m[68]=2;
    assert(layout(&shade) == UI_FILL);
    m[19]=94;
    assert(layout(&shade) == UI_KEEP);
    m[19]=0; m[68]=1;
    assert(layout(&shade) == UI_KEEP);
    float bx=0,by=1080,bw=1920,bh=-1080;
    float sx=(16.f/9)/(2670.f/1200);
    ui_transform(UI_FILL,sx,1,&bx,&by,&bw,&bh);
    assert(fabsf(bx + (1-sx)*bw/2)<.001f && fabsf(bw*sx-1920)<.001f);
    m[19]=0; m[23]=360;
    ui_quad wipe = {3,0x4fb3d55c47745276ULL,8,8,0x49,m};
    assert(layout(&wipe) == UI_FILL && layout(&text) == UI_LEFT);
    float x=0,y=1080,w=1920,h=-1080;
    ui_transform(UI_RIGHT,.5f,1,&x,&y,&w,&h);
    assert(x==480 && w==1920 && y==1080 && h==-1080);
    x=0;
    ui_transform(UI_COVER,1,1,&x,&y,&w,&h);
    assert(x==0 && w==1920 && y==1080 && h==-1080);
    ui_transform(UI_FILL,1,.9f,&x,&y,&w,&h);
    assert(x==0 && w==1920 && y==1140 && h==-1200);
    ui_quad slate = {4,0,1278,387,0x46,m};
    m[19]=m[23]=0;
    assert(layout(&slate) == UI_FILL);
    ui_quad map = {4,0,1500,720,0x3d,m};
    assert(layout(&map) == UI_KEEP);
    ui_quad icon = {4,0,48,48,0x49,m};
    m[19]=526; m[23]=-251;
    assert(layout(&icon) == UI_KEEP);
    m[19]=516; m[23]=170;
    assert(layout(&icon) == UI_KEEP);
    ui_quad corner = {4,0,79,187,0x48,m};
    m[19]=-640; m[23]=360;
    assert(layout(&corner) == UI_FILL);
    corner.frame++;
    assert(layout(&corner) == UI_KEEP);
}
'''
        with tempfile.TemporaryDirectory() as d:
            exe = pathlib.Path(d) / 'layout'
            subprocess.run(['cc', '-std=c11', '-Wall', '-Werror', '-I', str(ROOT / 'games'),
                            '-x', 'c', '-', '-lm', '-o', str(exe)], input=c, text=True, check=True)
            subprocess.run([str(exe)], check=True)

    def test_kinds_and_transaction(self):
        c=r'''
#include <assert.h>
#include "aspect_plan.h"
static unsigned char image[0x400];
static void put(unsigned o,uint32_t v) { memcpy(image+o,&v,4); }
static uint32_t get(unsigned o) { uint32_t v;memcpy(&v,image+o,4);return v; }
static float getf(unsigned o) { float f;memcpy(&f,image+o,4);return f; }
static void seed(void) { float r=16.0f/9.0f;memset(image,0,sizeof image);put(0x100,0xd280f008);put(0x104,0xf2c08708);memcpy(image+0x201,&r,4);put(0x300,1920); }
int main(void) {
 const char *bid="a6ce40dc3aedb1becacd2f1ff4515307";
 // Kirby and the Forgotten Land 1.1.0's row (mov x8,#1920), a float at an odd offset, a 32-bit width, and a row of another build
 const char *s="a6ce40dc3aedb1becacd2f1ff4515307,width_movz,m0x100,08f080d2;"
 "a6ce40dc3aedb1becacd2f1ff4515307,ratio_f32,m0x201,398ee33f;"
 "a6ce40dc3aedb1becacd2f1ff4515307,width_u32,m0x300,80070000;"
 "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb,width_u32,m0x300,80070000";
 struct asp_plan p;assert(asp_plan_parse(s,bid,&p)==3);
 // the shape: w:h, nothing for 16:9, junk or a shape outside 0.4..4
 assert(asp_shape("21:9")>2.33 && asp_shape("21:9")<2.34 && asp_shape("8:7")>1.14 && asp_shape("8:7")<1.15);
 assert(!asp_shape("16:9") && !asp_shape("1920:1080") && !asp_shape(NULL) && !asp_shape("") && !asp_shape("21:9x") && !asp_shape("0:9") && !asp_shape("9:1") && !asp_shape("1:9"));
 // 21:9: 1920 -> 2520, the MOVZ keeps its register and width; the half beside it is not touched
 seed();assert(asp_plan_apply(&p,image,sizeof image,asp_shape("21:9"))==3);
 assert(get(0x100)==(0xd2800008u|(2520u<<5)) && get(0x104)==0xf2c08708 && get(0x300)==2520);
 assert(getf(0x201)>2.3333f && getf(0x201)<2.3334f);
 // 8:7 (the second screen): 1920 -> 1234, even
 seed();assert(asp_plan_apply(&p,image,sizeof image,asp_shape("8:7"))==3);
 assert(get(0x100)==(0xd2800008u|(1234u<<5)) && get(0x300)==1234 && getf(0x201)>1.1428f && getf(0x201)<1.1429f);
 // one word that is not the expected one: nothing is written
 seed();put(0x300,1280);assert(asp_plan_apply(&p,image,sizeof image,asp_shape("21:9"))==-2);
 assert(get(0x100)==0xd280f008 && getf(0x201)>1.7777f && getf(0x201)<1.7778f);
 // a site outside the image
 seed();assert(asp_plan_apply(&p,image,0x300,asp_shape("21:9"))==-1 && get(0x100)==0xd280f008);
 // another build: no row; malformed specs
 assert(asp_plan_parse(s,"cccccccccccccccccccccccccccccccc",&p)==0 && p.n==0);
 assert(asp_plan_parse("",bid,&p)==0);
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,width_movz,m0x100",bid,&p)==-1);            // a field short
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,height_movz,m0x100,08f080d2",bid,&p)==-1);   // no such kind
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,width_movz,m0x102,08f080d2",bid,&p)==-1);    // code is word aligned
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,width_movz,m0x100,0887c0f2",bid,&p)==-1);    // a MOVK is not a MOVZ
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,ratio_f32,m0x200,0000803f",bid,&p)==-1);     // 1.0 is not 16/9
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,width_u32,m0x300,10000000",bid,&p)==-1);     // 16 is not a width
 assert(asp_plan_parse("A6CE40DC3AEDB1BECACD2F1FF4515307,width_u32,m0x300,80070000",bid,&p)==-1);     // build IDs are lower case
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,width_u32,c0x300,80070000",bid,&p)==-1);     // main only
 // Metroid Dread 2.1.0's pair (1600x900): the shape with about the same pixel count; Fire Emblem: Three Houses 1.2.0's two calls made NOPs
 const char *d="a6ce40dc3aedb1becacd2f1ff4515307,area_width_u32,m0x300,40060000;a6ce40dc3aedb1becacd2f1ff4515307,area_height_u32,m0x304,84030000;"
 "a6ce40dc3aedb1becacd2f1ff4515307,nop,m0x100,bb611394";
 assert(asp_plan_parse(d,bid,&p)==3);
 memset(image,0,sizeof image);put(0x300,1600);put(0x304,900);put(0x100,0x941361bb);
 assert(asp_plan_apply(&p,image,sizeof image,asp_shape("21:9"))==3 && get(0x300)==1834 && get(0x304)==786 && get(0x100)==0xd503201f);
 memset(image,0,sizeof image);put(0x300,1600);put(0x304,900);put(0x100,0x941361bb);
 assert(asp_plan_apply(&p,image,sizeof image,asp_shape("8:7"))==3 && get(0x300)==1282 && get(0x304)==1122);
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,nop,m0x100,08f080d2",bid,&p)==-1);           // only a BL becomes a NOP
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,nop,m0x101,bb611394",bid,&p)==-1);           // code is word aligned
 // Breath of the Wild 1.6.0's sites: fdiv s0,s0,s1 and ldr s0,[x0,#0xb0] become fmov s0,#imm8. 4:3 gives the word of the community's 4:3 patch (1.3125)
 const char *b="a6ce40dc3aedb1becacd2f1ff4515307,ratio_fmov,m0x100,0018211e;a6ce40dc3aedb1becacd2f1ff4515307,ratio_fmov,m0x104,00b040bd";
 assert(asp_plan_parse(b,bid,&p)==2);
 assert(!asp_shape("1921:1080") && asp_picture_shape("1921:1080",1)==1921.0/1080);
 assert(!asp_picture_shape("1920:1080",1) && !asp_picture_shape("4:1",1));
 uint32_t words[ASP_ROWS], slots[32], branch;
 assert(asp_branch(0x8000000,0,&branch) && branch==0x16000000u);
 assert(!asp_branch(0,0x8000000,&branch) && !asp_branch(0x8000004,0,&branch) && !asp_branch(1,4,&branch));
 const double shapes[]={16.0/10,21.0/9,32.0/9,3440.0/1440,1921.0/1080};
 for(unsigned j=0;j<sizeof shapes/sizeof *shapes;j++) {
    uintptr_t base=(uintptr_t)slots-0x200;
    for(unsigned i=0;i<p.n;i++) put(p.row[i].off,p.row[i].expected);
    assert(asp_plan_prepare(&p,image,sizeof image,shapes[j],words)==2);
    assert(asp_precise_words(&p,base,(float)shapes[j],slots,words));
    assert(get(0x100)==p.row[0].expected);
    asp_publish(&p,image,words);
    for(unsigned i=0;i<p.n;i++) {
       float actual;
       memcpy(&actual,slots+16*i+2,4);
       assert(actual==(float)shapes[j]);
       assert(get(p.row[i].off)==(0x14000000u | (0x100+60*i)/4));
       assert(slots[16*i]==0x1c000040u);
       assert(slots[16*i+1]==(0x14000000u | (0x4000000u-(0x100+60*i)/4)));
    }
    assert(!asp_precise_words(&p,base-0x8000000,(float)shapes[j],slots,words));
 }
 memset(image,0,sizeof image);put(0x100,0x1e211800);put(0x104,0xbd40b000);
 assert(asp_plan_apply(&p,image,sizeof image,asp_shape("4:3"))==2 && get(0x100)==0x1e2eb000 && get(0x104)==0x1e2eb000);
 assert(asp_fmov_value(0x75)==1.3125 && asp_fmov_value(0x70)==1.0 && asp_fmov_value(0x00)==2.0 && asp_fmov_value(0x60)==0.5);
 for (double s=0.4;s<4.0;s+=0.01) { double v=asp_fmov_value(asp_fmov_imm8(s));assert(fabs(v/s-1)<0.032); }   // every shape has a value within 3.2 %
 assert(asp_fmov_value(asp_fmov_imm8(21.0/9))==2.375 && asp_fmov_value(asp_fmov_imm8(31.0/27))==1.125);
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,ratio_fmov,m0x100,08f080d2",bid,&p)==-1);    // a MOVZ leaves no ratio in a float register
 // the float 16/9 built in a register (mov w8,#0x8e39; movk w8,#0x3fe3,lsl #16): the two halves become the shape's, the register kept
 const char *m="a6ce40dc3aedb1becacd2f1ff4515307,ratio_movz,m0x100,28c79152;a6ce40dc3aedb1becacd2f1ff4515307,ratio_movk,m0x104,68fca772";
 assert(asp_plan_parse(m,bid,&p)==2);
 memset(image,0,sizeof image);put(0x100,0x5291c728);put(0x104,0x72a7fc68);
 assert(asp_plan_apply(&p,image,sizeof image,asp_shape("21:9"))==2);
 { float f=21.0f/9.0f;uint32_t b;memcpy(&b,&f,4);assert(get(0x100)==(0x52800008u|((b&0xffff)<<5)) && get(0x104)==(0x72a00008u|((b>>16)<<5))); }
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,ratio_movz,m0x100,08f080d2",bid,&p)==-1);    // a MOVZ of another number
 assert(asp_plan_parse("a6ce40dc3aedb1becacd2f1ff4515307,ratio_movk,m0x104,28c79152",bid,&p)==-1);    // the halves are not interchangeable
 return 0;
}'''
        with tempfile.TemporaryDirectory() as d:
            src=pathlib.Path(d)/'t.c';src.write_text(c)
            exe=pathlib.Path(d)/'t'
            subprocess.run(['cc','-std=c11','-D_GNU_SOURCE','-Wall','-Werror','-I',str(ROOT / 'engine/host'),str(src),'-lm','-o',str(exe)],check=True)
            subprocess.run([str(exe)],check=True)
    def test_profile_rows_are_well_formed(self):
        """Every aspect_plan row in games: five fields, a known kind, and a main build of the same profile (build.gradle aspectPlanOf's rule)."""
        seen=0
        for tsv in sorted((ROOT / 'games').glob('*/game.tsv')):
            rows=[l.split('\t') for l in tsv.read_text(encoding='utf-8').splitlines() if l.startswith('aspect_plan\t')]
            if not rows: continue
            seen+=len(rows)
            text=tsv.read_text(encoding='utf-8')
            for r in rows:
                self.assertEqual(len(r),5,f'{tsv}: {r}')
                self.assertRegex(r[1],r'^[0-9a-f]{32}$');self.assertIn(r[2],('ratio_f32','width_movz','width_u32','area_width_u32','area_height_u32','nop','ratio_fmov','ratio_movz','ratio_movk','perspective_pair','center_xy','center_x','center_y'))
                self.assertRegex(r[3],r'^m0x[0-9a-f]+$');self.assertRegex(r[4],r'^[0-9a-f]{8}$')
                self.assertIn(f'main={r[1]}',text,f'{tsv}: {r[1]} is not one of the profile\'s main builds')
        self.assertGreater(seen,0)
    def test_every_profile_plan_passes_the_loader_parser(self):
        """Each profile's rows as the launcher passes them (DM_ASPECT_PLAN): the loader's parser takes every row, and every row has a word for a wide and a narrow shape."""
        c=r'''
#include <assert.h>
#include "aspect_plan.h"
int main(int argc,char **argv) {
 struct asp_plan p;int n=asp_plan_parse(argv[2],argv[1],&p);
 if (n!=atoi(argv[3])) { printf("parse %d, want %s\n",n,argv[3]);return 1; }
 if (n && p.row[0].kind=='p') {
    uint32_t slots[16*ASP_ROWS]={0}, words[ASP_ROWS]={0};
    const float ratios[]={1.6f,2670.f/1200,21.f/9,32.f/9};
    for(unsigned j=0;j<sizeof ratios/sizeof *ratios;j++) {
       float ratio=ratios[j];
       uintptr_t base=(uintptr_t)slots-0x2000000;
       assert(asp_precise_words(&p,base,ratio,slots,words));
       for(unsigned i=0;i<p.n;i++) {
          char kind=p.row[i].kind;
          uint32_t *slot=slots+16*i;
          int wide=ratio>ASP_K169;
          if ((wide && kind=='y') || (!wide && kind=='x')) {
             assert(words[i]==p.row[i].expected);
             continue;
          }
          assert(slot[0]==p.row[i].expected && (words[i]>>26)==5);
          float value;
          if (kind=='p') {
             memcpy(&value,slot+13,4);
             assert(value==ratio);
             memcpy(&value,slot+12,4);
             assert(fabs(value-fmax(1.,ASP_K169/ratio))<1e-6);
          } else {
             memcpy(&value,slot+14,4);
             assert(fabs(value-(wide ? ASP_K169/ratio : ratio/ASP_K169))<1e-6);
             unsigned reg=(p.row[i].expected>>(kind=='c' && !wide ? 10:0))&31;
             assert((slot[8]&31)==reg && ((slot[8]>>5)&31)==reg);
          }
       }
    }
 }
 const char *shapes[]={"21:9","8:7","31:27","4:3","20:9"};
 for (int s=0;s<5;s++) for (unsigned i=0;i<p.n;i++) { uint32_t w;if (!asp_word(&p.row[i],asp_shape(shapes[s]),&w)) { printf("row %u has no word for %s\n",i,shapes[s]);return 1; } }
 return 0;
}'''
        with tempfile.TemporaryDirectory() as d:
            src=pathlib.Path(d)/'t.c';src.write_text(c)
            exe=pathlib.Path(d)/'t'
            subprocess.run(['cc','-std=c11','-D_GNU_SOURCE','-Wall','-Werror','-I',str(ROOT / 'engine/host'),str(src),'-lm','-o',str(exe)],check=True)
            games=0
            for tsv in sorted((ROOT / 'games').glob('*/game.tsv')):
                rows=[l.split('\t') for l in tsv.read_text(encoding='utf-8').splitlines() if l.startswith('aspect_plan\t')]
                builds=sorted({r[1] for r in rows})
                for b in builds:
                    mine=[r for r in rows if r[1]==b]
                    spec=';'.join(','.join(r[1:5]) for r in rows)
                    out=subprocess.run([str(exe),b,spec,str(len(mine))],capture_output=True,text=True)
                    self.assertEqual(out.returncode,0,f'{tsv}: {out.stdout}')
                games+=bool(rows)
            self.assertGreater(games,0)
if __name__=='__main__':
    unittest.main()
