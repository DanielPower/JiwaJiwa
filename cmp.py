import sys, glob, os, hashlib, subprocess
def raw(p):
    out=subprocess.run(['ffmpeg','-loglevel','error','-i',p,'-f','rawvideo','-pix_fmt','rgb24','-'],capture_output=True,check=True).stdout
    return out
W=1080
d=sys.argv[1]
for b in sorted(glob.glob(d+'/before-*.png')):
    a=b.replace('/before-','/after-'); name=os.path.basename(b)[7:-4]
    if not os.path.exists(a): print(name,'MISSING'); continue
    rb,ra=raw(b),raw(a)
    if rb==ra: print(f"{name}: identical ({len(rb)//3//W} px rows, sha {hashlib.sha256(rb).hexdigest()[:12]})"); continue
    rows=[y for y in range(len(rb)//(3*W)) if rb[y*3*W:(y+1)*3*W]!=ra[y*3*W:(y+1)*3*W]]
    print(f"{name}: DIFFER, rows {rows[0]}-{rows[-1]} ({len(rows)} rows)")
