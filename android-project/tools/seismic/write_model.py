import json,re,numpy as np,ref
b,s=ref.run((8,.3),False);np.savez('model.npz',b=b,s=s);sts=json.load(open('sts.json'));cs=json.load(open('cs.json'))
txt=''.join(f'{la:.2f} {lo:.2f} {cs.index(c)} {v:+.2f};' for (la,lo,c),v in zip(sts,s));L=[txt[i:i+150] for i in range(0,len(txt),150)]
p='/home/claude/main/android-project/app/src/main/java/io/atmos/weather/earthquake/ShakingModel.kt';t=open(p).read()
i=t.index('private const val SITES = ')+len('private const val SITES = ');j=t.index('\n}\n',i);t=t[:i]+' +\n        '.join('"'+l+'"' for l in L)+t[j:]
a=t.index('        return 2.2455');k=t.index('\n',a);t=t[:a]+f"        return {b[0]:.4f} + {b[1]:.4f} * (m - 5.5) - {-b[2]:.4f} * far + {b[3]:.4f} * (m - 5.5) * far - {-b[4]:.4f} * (r - 60) / 100 + {b[5]:.4f} * (q.depth.coerceAtMost(120.0) - 20) / 50"+t[k:]
t=t.replace("(8 * 10.0.pow(.45 * (m - 6)))","(8 * 10.0.pow(.3 * (m - 6)))").replace("(six rounds, 4,760 counties): the grade is right for 57 in 100 and within\n * one for 97; the old formula, without the ground, for 47 and 96.","(six rounds, 4,747 counties): the grade is right for 58 in 100 and within\n * one for 97; the old formula, without the ground, for 47 and 96.")
open(p,'w').write(t)
