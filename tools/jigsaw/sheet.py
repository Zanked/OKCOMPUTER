import sys
from PIL import Image
N=sys.argv[2:];S=Image.new('RGB',(4*400,-(-len(N)//4)*268))
for i,n in enumerate(N):S.paste(Image.open(f'/tmp/jp2/{n}.png').crop((108,72,372,248)).resize((396,264),0),(i%4*400,i//4*268))
S.save(sys.argv[1])
