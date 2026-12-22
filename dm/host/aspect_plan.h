// PEANUTS: exact-build aspect rows (game.tsv aspect_plan). A game that builds its screen shape from one 16:9 number (a ratio, or a
// width beside a fixed height) follows the picture's shape (DM_VK_PICTURE_ASPECT=<w>:<h>, vka_present.c) with a profile row and no
// code of its own: the loader checks the word the row expects and writes the value for the chosen shape, before code is sealed.
// Spec (DM_ASPECT_PLAN): "<main build, 32 hex>,<kind>,m0x<offset in main>,<expected word, 8 hex as in the file>" rows, ';' between.
// Kinds: ratio_f32 (a float 16/9 becomes the shape), width_movz (a MOVZ's imm16 width for 16:9 becomes the width for the shape),
// width_u32 (the same for a 32-bit width in data), area_width_u32 and area_height_u32 (a 16:9 width and height that change together,
// the pixel count about kept), nop (a BL the shape makes needless), ratio_fmov (an FDIV or LDR that leaves the ratio in a float
// register becomes FMOV #imm8: the nearest value that instruction holds, within 3.2 % of the shape), ratio_movz and ratio_movk (the two
// halves of the float 16/9 built in a register become the shape's). All rows are checked before any is written.
#ifndef DM_ASPECT_PLAN_H
#define DM_ASPECT_PLAN_H
#include "fpslocker_plan.h"
#include <math.h>
#include <stdio.h>
#define ASP_ROWS 64
#define ASP_TEXT 8192
#define ASP_K169 (16.0 / 9.0)
struct asp_row {
  char kind;   // 'r' ratio_f32, 'w' width_movz, 'u' width_u32, 'a' area_width_u32, 'h' area_height_u32, 'n' nop, 'f' ratio_fmov, 'l' ratio_movz, 'k' ratio_movk
  uint64_t off;
  uint32_t expected;
};
struct asp_plan {
  struct asp_row row[ASP_ROWS];
  unsigned n;
};
// DM_VK_PICTURE_ASPECT=<w>:<h> -> w / h, or 0 (unset, invalid, outside 0.4..4, or within 0.02 of 16:9): wide_shape.h's rule
static inline double asp_picture_shape(const char *e, int precise) {
  int w = 0, h = 0;
  char tail;
  if (!e || sscanf(e, "%d:%d%c", &w, &h, &tail) != 2 || w <= 0 || h <= 0)
    return 0;
  double a = (double)w / h;
  return a > 0.4 && a < 4.0 && (precise ? a != ASP_K169 : fabs(a - ASP_K169) >= 0.02) ? a : 0;
}
static inline double asp_shape(const char *e) { return asp_picture_shape(e, 0); }
// A 16:9 width for the shape: even, as render sizes are
static inline uint32_t asp_width(uint32_t w169, double shape) {
  return (uint32_t)(lround(w169 * shape / ASP_K169 / 2.0) * 2);
}
// FMOV's 8-bit immediate nearest a shape, and its value: (16 + m) / 16 * 2^e, m 0..15, e -3..4. Between 0.4 and 4 a shape is within 3.2 % of one.
static inline double asp_fmov_value(unsigned imm8) {
  int r = ((imm8 & 0x40) ? 0 : 4) | ((imm8 >> 4) & 3);   // NOT(b):c:d
  return ldexp((16 + (imm8 & 15)) / 16.0, r - 3);
}
static inline unsigned asp_fmov_imm8(double shape) {
  unsigned best = 0x70;   // 1.0
  for (unsigned r = 0; r < 8; r++)
    for (unsigned m = 0; m < 16; m++) {
      unsigned imm8 = ((r & 4) ? 0 : 0x40) | ((r & 3) << 4) | m;
      if (fabs(asp_fmov_value(imm8) - shape) < fabs(asp_fmov_value(best) - shape))
        best = imm8;
    }
  return best;
}
// The word a row writes for the shape, from the word it expects; 0 when the expected word is not what the kind takes
static inline int asp_word(const struct asp_row *r, double shape, uint32_t *out) {
  if (r->kind == 'x' || r->kind == 'y' || r->kind == 'c') {
    *out = r->expected;
    if ((r->expected & 31u) == 31) return 0;
    if (r->kind == 'c')
      return (r->expected & 0xffc00000u) == 0x2d400000u && ((r->expected >> 10) & 31u) != 31 &&
             ((r->expected >> 10) & 31u) != (r->expected & 31u);
    return (r->expected & 0xffc00000u) == 0xbd400000u;
  }
  if (r->kind == 'p') {
    *out = r->expected; // perspective pair requires a helper, never a single-word replacement
    return (r->expected & 0xffc00000u) == 0x2d400000u && (r->expected & 31u) != ((r->expected >> 10) & 31u);
  }
  if (r->kind == 'r') {
    float f;
    memcpy(&f, &r->expected, 4);
    if (!(fabs((double)f - ASP_K169) < 0.01))
      return 0;
    f = (float)shape;
    memcpy(out, &f, 4);
    return 1;
  }
  if (r->kind == 'w') {   // MOVZ, 32 or 64 bit, any shift: sf 10 100101 hw imm16 Rd
    if ((r->expected & 0x7f800000u) != 0x52800000u)
      return 0;
    uint32_t imm = (r->expected >> 5) & 0xffff, w = asp_width(imm, shape);
    if (imm < 64 || w < 64 || w > 0xffff)
      return 0;
    *out = (r->expected & ~(0xffffu << 5)) | (w << 5);
    return 1;
  }
  if (r->kind == 'u') {
    uint32_t w = asp_width(r->expected, shape);
    if (r->expected < 64 || r->expected > 16384 || w < 64 || w > 65535)
      return 0;
    *out = w;
    return 1;
  }
  if (r->kind == 'a' || r->kind == 'h') {   // a width and a height kept beside each other: the shape with about the 16:9 size's pixel count
    double q = sqrt(shape / ASP_K169);
    uint32_t v = (uint32_t)(lround(r->expected * (r->kind == 'a' ? q : 1.0 / q) / 2.0) * 2);
    if (r->expected < 64 || r->expected > 16384 || v < 64 || v > 65535)
      return 0;
    *out = v;
    return 1;
  }
  if (r->kind == 'f') {   // an instruction that leaves the 16:9 ratio in a float register (FDIV Sd,Sn,Sm or LDR St,[Xn,#imm]) becomes FMOV Sd,#imm8
    if ((r->expected & 0xffe0fc00u) != 0x1e201800u && (r->expected & 0xffc00000u) != 0xbd400000u)
      return 0;
    *out = 0x1e201000u | ((uint32_t)asp_fmov_imm8(shape) << 13) | (r->expected & 0x1f);
    return 1;
  }
  if (r->kind == 'l' || r->kind == 'k') {   // the float 16/9 built in a register: MOVZ Wn,#0x8e39 then MOVK Wn,#0x3fe3,LSL #16. Each half becomes the shape's
    float f = (float)shape;
    uint32_t bits;
    memcpy(&bits, &f, 4);
    if (r->kind == 'l' ? (r->expected & 0x7fffffe0u) != (0x52800000u | (0x8e39u << 5)) : (r->expected & 0x7fffffe0u) != (0x72a00000u | (0x3fe3u << 5)))
      return 0;
    *out = (r->expected & ~(0xffffu << 5)) | ((r->kind == 'l' ? bits & 0xffff : bits >> 16) << 5);
    return 1;
  }
  if (r->kind == 'n') {   // a call the shape makes needless (a BL), made a NOP
    if ((r->expected >> 26) != 0x25)
      return 0;
    *out = 0xd503201fu;
    return 1;
  }
  return 0;
}
// The rows of `build` (their count), or -1 on a malformed spec. A row of another build is checked for form and left out.
static inline int asp_plan_parse(const char *spec, const char *build, struct asp_plan *out) {
  struct asp_plan plan = {0};
  char buf[ASP_TEXT];
  if (!spec || !*spec) {
    *out = plan;
    return 0;
  }
  if (strlen(spec) >= sizeof buf)
    return -1;
  strcpy(buf, spec);
  char *save = NULL;
  for (char *line = strtok_r(buf, ";", &save); line; line = strtok_r(NULL, ";", &save)) {
    char *f[4], *p = line;
    for (unsigned i = 0; i < 4; i++) {
      f[i] = p;
      char *comma = strchr(p, ',');
      if (i < 3) {
        if (!comma)
          return -1;
        *comma = 0;
        p = comma + 1;
      } else if (comma)
        return -1;
    }
    if (strlen(f[0]) != 32)
      return -1;
    for (unsigned i = 0; i < 32; i++)
      if (!strchr("0123456789abcdef", f[0][i]))
        return -1;
    struct asp_row r = {0};
    r.kind = !strcmp(f[1], "ratio_f32") ? 'r' : !strcmp(f[1], "width_movz") ? 'w' : !strcmp(f[1], "width_u32") ? 'u'
             : !strcmp(f[1], "area_width_u32") ? 'a' : !strcmp(f[1], "area_height_u32") ? 'h' : !strcmp(f[1], "nop") ? 'n' : !strcmp(f[1], "ratio_fmov") ? 'f'
             : !strcmp(f[1], "ratio_movz") ? 'l' : !strcmp(f[1], "ratio_movk") ? 'k' : !strcmp(f[1], "perspective_pair") ? 'p'
             : !strcmp(f[1], "center_xy") ? 'c' : !strcmp(f[1], "center_x") ? 'x' : !strcmp(f[1], "center_y") ? 'y' : 0;
    if (!r.kind || f[2][0] != 'm' || !fpw_plan_hex(f[2] + 1, &r.off) || !fpw_plan_word(f[3], &r.expected))
      return -1;
    if (strchr("wnflkpcxy", r.kind) && (r.off & 3))
      return -1;
    uint32_t probe;
    if (!asp_word(&r, 21.0 / 9.0, &probe))   // the expected word must be one the kind takes, whatever the build
      return -1;
    if (!strcmp(f[0], build)) {
      if (strchr("cxy", r.kind) && (!plan.n || plan.row[0].kind != 'p')) return -1;
      if (plan.n == ASP_ROWS)
        return -1;
      plan.row[plan.n++] = r;
    }
  }
  *out = plan;
  return (int)plan.n;
}
// Writes every row's word for the shape: the count, -1 (a site outside the image), -2 (a word that is not the expected one) or
// -3 (a width the shape cannot take). Nothing is written unless every row passes.
static inline int asp_plan_prepare(const struct asp_plan *plan, const uint8_t *image, uint64_t size, double shape, uint32_t words[ASP_ROWS]) {
  for (unsigned i = 0; i < plan->n; i++) {
    const struct asp_row *r = &plan->row[i];
    if (r->off > size || size - r->off < 4)
      return -1;
    uint32_t old;
    memcpy(&old, image + r->off, 4);
    if (old != r->expected)
      return -2;
    if (!asp_word(r, shape, &words[i]))
      return -3;
  }
  return (int)plan->n;
}

// Direct A64 branches preserve flags and the link register. Both directions must fit imm26.
static inline int asp_branch(uintptr_t from, uintptr_t to, uint32_t *word) {
  if (((from | to) & 3) || (to >= from ? to - from >= 0x8000000u : from - to > 0x8000000u)) return 0;
  *word = 0x14000000u | (uint32_t)(((to - from) >> 2) & 0x03ffffffu);
  return 1;
}

// A perspective_pair loads tan(vertical FOV / 2) and aspect. Replay that load and change only
// 16:9 projections. Narrow windows keep the horizontal field by increasing the tangent.
// Save both scratch registers. EOR + CBNZ preserve the incoming condition flags.
static inline int asp_perspective(const struct asp_row *r, uintptr_t site, float ratio, uint32_t *s, uint32_t *word) {
  if (!asp_branch(site, (uintptr_t)s, word) || !asp_branch((uintptr_t)(s + 11), site + 4, &s[11])) return 0;
  unsigned tangent = r->expected & 31u, aspect = (r->expected >> 10) & 31u;
  float factor = ratio < ASP_K169 ? (float)ASP_K169 / ratio : 1.0f;
  s[0] = r->expected;
  s[1] = 0xa9bf47f0u;                       // stp x16,x17,[sp,#-16]!
  s[2] = 0x1e260010u | (aspect << 5);      // fmov w16,Sa
  s[3] = 0x5291c731u; s[4] = 0x72a7fc71u; // w17 = float bits of 16/9
  s[5] = 0x4a110210u;                       // eor w16,w16,w17
  s[6] = 0x35000090u;                       // cbnz w16,slot[10]
  s[7] = 0x1c0000a0u | aspect;             // ldr Sa,slot[12]
  s[8] = 0x1e200800u | (aspect << 16) | (tangent << 5) | tangent;
  s[9] = 0x1c000080u | aspect;             // ldr Sa,slot[13]
  s[10] = 0xa8c147f0u;                      // ldp x16,x17,[sp],#16
  memcpy(s + 12, &factor, 4);
  memcpy(s + 13, &ratio, 4);
  return 1;
}

// The camera stores aspect, horizontal center and vertical center as consecutive floats.
// Keep off-axis views anchored to the fitted UI, leaving other camera shapes untouched.
static inline int asp_center(const struct asp_row *r, uintptr_t site, float ratio, uint32_t *s, uint32_t *word) {
  unsigned load = r->expected, base = (load >> 5) & 31u;
  unsigned offset = r->kind == 'c' ? (load >> 15) & 127u : (load >> 10) & 4095u;
  unsigned back = r->kind == 'y' ? 2 : 1;
  if (offset < back || (r->kind == 'c' && offset >= 64) || base == 31) return 0;
  int wide = ratio > (float)ASP_K169;
  if ((wide && r->kind == 'y') || (!wide && r->kind == 'x')) { *word = load; return 1; }
  unsigned reg = (r->kind == 'c' && !wide ? load >> 10 : load) & 31u;
  float scale = wide ? (float)ASP_K169 / ratio : ratio / (float)ASP_K169;
  if (!asp_branch(site, (uintptr_t)s, word) || !asp_branch((uintptr_t)(s + 11), site + 4, &s[11])) return 0;
  s[0] = load;
  s[1] = 0xa9bf47f0u; // stp x16,x17,[sp,#-16]!
  s[2] = 0xb9400010u | ((offset-back) << 10) | (base << 5);
  s[3] = 0x18000191u; // ldr w17,slot[15]
  s[4] = 0x4a110210u;
  s[5] = 0x350000b0u; // cbnz w16,slot[10]
  s[6] = 0x3c9f0fffu; // str q31,[sp,#-16]!
  s[7] = 0x1c0000ffu; // ldr s31,slot[14]
  s[8] = 0x1e3f0800u | (reg << 5) | reg;
  s[9] = 0x3cc107ffu; // ldr q31,[sp],#16
  s[10] = 0xa8c147f0u;
  memcpy(s+14, &scale, 4);
  s[15] = 0x3fe38e39u;
  return 1;
}

// One slot per row. Load the float into the original destination and resume at
// the next instruction. The caller seals the helper page before publishing any branches.
static inline int asp_precise_words(const struct asp_plan *plan, uintptr_t base, float ratio,
                                    uint32_t *slots, uint32_t words[ASP_ROWS]) {
  for (unsigned i = 0; i < plan->n; i++) {
    const struct asp_row *r = &plan->row[i];
    uint32_t *slot = slots + 16 * i;
    uintptr_t site = base + r->off;
    if (r->kind == 'p') {
      if (!asp_perspective(r, site, ratio, slot, &words[i])) return 0;
      continue;
    }
    if (strchr("cxy", r->kind)) {
      if (!asp_center(r, site, ratio, slot, &words[i])) return 0;
      continue;
    }
    if (r->kind != 'f') return 0;
    if (!asp_branch(site, (uintptr_t)slot, &words[i]) ||
        !asp_branch((uintptr_t)(slot + 1), site + 4, &slot[1])) return 0;
    slot[0] = 0x1c000040u | (r->expected & 31u); // ldr Sd, PC+8
    memcpy(slot + 2, &ratio, sizeof ratio);
  }
  return 1;
}

static inline void asp_publish(const struct asp_plan *plan, uint8_t *image, const uint32_t words[ASP_ROWS]) {
  for (unsigned i = 0; i < plan->n; i++)
    memcpy(image + plan->row[i].off, &words[i], 4);
}

static inline int asp_plan_apply(const struct asp_plan *plan, uint8_t *image, uint64_t size, double shape) {
  uint32_t words[ASP_ROWS];
  int n = asp_plan_prepare(plan, image, size, shape, words);
  if (n > 0) asp_publish(plan, image, words);
  return n;
}
#endif
