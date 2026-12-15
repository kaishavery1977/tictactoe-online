"""Recompute ghfind sub-scores (port of FindAny/ghfind scoring/src/score.ts core
formulas, simplified where noted) to verify Kais' current score and exact
'excellent' targets. Run: python tools/ghfind_targets.py"""
import math

def log_ratio(v, full):
    return 0.0 if v <= 0 else min(math.log10(v + 1) / math.log10(full + 1), 1.0)

def maturity(age_years, active_years):
    span = 0 if active_years == 0 else 1 if active_years == 1 else 2 if active_years == 2 else 3
    return round(min(age_years / 6.0, 1.0) * 7 + span, 1)

def original(total_stars, max_stars, substance=1.0):
    star_pts = log_ratio(total_stars, 5000) * 7 + log_ratio(max_stars, 2000) * 5
    return round(star_pts + substance * 6, 1)

def community(followers, following):
    f = log_ratio(followers, 2000) * 5
    if following > 2000 and followers < following * 0.3: r = 0.0
    elif following == 0: r = 3.0 if followers > 0 else 0.0
    else:
        ratio = followers / following
        r = 3 if ratio >= 2 else 2 if ratio >= 1 else 1.5 if ratio >= 0.5 else 1
    return round(f + r, 1)

def authenticity(last_year, days_since, types):
    rec = 0.0 if days_since is None else 4.5 if days_since <= 90 else 2.0 if days_since <= 365 else 0.0
    return round(log_ratio(last_year, 2000) * 8 + rec + min(types, 4) * 1.125, 1)

def prestige_signal(max_impact_stars):
    return log_ratio(max_impact_stars, 100_000)

def recognition_cap(effective_external):
    # 20 + 7*(1-exp(-effective/80)); effective = external merged PRs + own*community
    return 20 + 7 * (1 - math.exp(-effective_external / 80))

print("== VERIFY CURRENT (ghfind.com/u/kaishavery1977: 1.6 / 7.9 / 17.6 / 0 / 0 / 13.0 = 40.1) ==")
print("maturity  0.5yr, 1 active yr      ->", maturity(0.5, 1), "(expect 1.6)")
print("original  5 stars, max 1, subst 1 ->", original(5, 1), "(expect 7.9)")
print("community 0 followers            ->", community(0, 0), "(expect 0.0)")
print("authentic 129 contribs, recent, 3 types ->", authenticity(129, 30, 3), "(expect ~13.0)")
print("contrib volume: logRatio(35 merged,200)*16 =", round(log_ratio(35, 200) * 16, 1),
      "+ acceptance 6 + issues ~0 -> raw ~16.8, saturated toward ceiling ~20 -> 17.6")
print()
print("== EXCELLENT TARGETS ==")
print("\n1) Account maturity /10  (age/6*7 + active-years span 0/1/2/3)")
for age, act in [(1,1),(2,2),(3,3),(4,3),(5,3),(6,3)]:
    print(f"   age {age}y, active {act}y -> {maturity(age,act)}/10")
print("   -> 9+/10 needs ~5.1 years old + 3 active years. Time-only; stay active every year.")
print("\n2) Original & Led /18  (stars: logRatio(total,5000)*7 + logRatio(max,2000)*5, +6 if best repo substance=1.0)")
for tot, mx in [(5,1),(50,20),(100,50),(500,200),(1000,500),(2000,1000),(5000,2000)]:
    print(f"   total {tot:>5} stars, top repo {mx:>4} -> {original(tot,mx)}/18")
print("   Substance=1.0 already (size+language+desc>=20+README>=800 chars+install/usage keyword+pushed<180d).")
print("\n3) Contribution quality /27  (volume logRatio(merged,200)*16 + acceptance*6 + issues logRatio(issues,100)*5,")
print("   soft-saturated toward evidence ceiling: prestige + recognition cap 20+7*(1-exp(-eff/80)))")
for eff in [0, 20, 80, 150, 200, 400]:
    print(f"   effective external/own-community PRs {eff:>3} -> recognition ceiling {recognition_cap(eff):.1f}/27")
for merged, issues in [(35,0),(100,25),(200,100)]:
    print(f"   merged {merged}, issues {issues}: volume {log_ratio(merged,200)*16:.1f} + acceptance 6.0 + issues {log_ratio(issues,100)*5:.1f}")
print("   prestige signal: max impact repo stars 200 -> %.2f | 1k -> %.2f | 10k -> %.2f | 100k -> %.2f"
      % (prestige_signal(200), prestige_signal(1000), prestige_signal(10000), prestige_signal(100000)))
print("   -> ~24+/27 needs ~200 merged PRs, ~100% acceptance, ~100 issues created, AND 80+ effective")
print("      external PRs incl. code PRs in a ~10k-star+ repo (strong prestige at signal>=0.80).")
print("\n4) Ecosystem /20  (external repos >=200 stars, non-fork; full prestige at 12 merged PRs or 40 commits per repo;")
print("   depth saturates with total landed work; breadth across repos; >=6 months tenure for full weight)")
print("   -> excellent 17-20: sustained code contributions to 5-8 repos >=200 stars, incl. 1-2 repos >=10k stars.")
print("   -> doc-only PRs discounted (class quality floor 0.45); trivial <=5-line PRs hurt (farm signal).")
print("\n5) Community /8  (followers logRatio(x,2000)*5 + ratio pts, max +3 when followers>=2x following)")
for f, fo in [(0,0),(50,25),(100,50),(300,100),(500,250),(1000,500),(2000,1000)]:
    print(f"   {f} followers / {fo} following -> {community(f,fo)}/8")
print("\n6) Activity authenticity /17  (contribs logRatio(x,2000)*8 + recency 4.5 if <90d + types*1.125, max 4 types)")
for c, t in [(129,3),(500,4),(1000,4),(2000,4)]:
    print(f"   {c} contribs/yr, {t} types, active <90d -> {authenticity(c,30,t)}/17")
print("\nRating ladder: Lv=floor(score); 60 Deity Transformation, 70 Spatial Tempering, 80 Body Integration, 90+ Grand Ascension.")
print("Penalties: up to -25 for templated PR flooding, trivial-PR farming, star/follower inflation - never buy/farm.")
