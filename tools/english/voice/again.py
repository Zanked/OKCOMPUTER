"""Второй проход для сомнительных коротких слов: слушаем их после «The word is…» — так распознаватель понимает и короткие.
again.py папка (ogg и log*.txt) — заменяет записи, где нашлась лучше"""
import sys,os,glob,subprocess,difflib,numpy as np
from say import *
import sherpa_onnx
D=sys.argv[1];k=Kokoro('kokoro-v1.0.onnx','voices-v1.0.bin');d=glob.glob('sherpa-onnx-*parakeet*')[0]+'/'
asr=sherpa_onnx.OfflineRecognizer.from_transducer(encoder=d+'encoder.int8.onnx',decoder=d+'decoder.int8.onnx',joiner=d+'joiner.int8.onnx',tokens=d+'tokens.txt',num_threads=2,model_type='nemo_transducer')
car,sr=k.create('The word is,',voice='bf_emma',speed=1,lang='en-gb');car=trim(np.asarray(car),sr)
SAME={'eye':'i','sea':'see','write':'right','no':'know','ore':'or','buy':'by bye','flour':'flower','wear':'where','weigh':'way','hire':'higher','ate':'eight','four':'for','high':'hi','wood':'would','whole':'hole','too':'to two','rain':'reign','scene':'seen','won':'one','son':'sun','meat':'meet','mail':'male','pair':'pear','fair':'fare','bear':'bare','sauce':'source','source':'sauce','wheat':'weed','our':'hour are','bow':'beau bo','soar':'saw sore','saw':'sore soar','law':'lore','loop':'loupe','role':'roll','aroma':'a roma','queue':'q cue','path':'pass','ally':'alli ellie','earn':'urn','fee':'fi','poor':'pour','pour':'poor paw','pool':'pull','rough':'ruff','calm':'karm','coal':'cole kohl','bee':'b be','tea':'t tee','we':'wee','she':'c','ear':'year','i':'eye'}
def score(t,a):
    z=np.zeros(int(.12*sr),np.float32);x=np.concatenate([z,car,z,a.astype(np.float32),z,z]);s=asr.create_stream();s.accept_waveform(sr,x);asr.decode_stream(s);h=norm(s.result.text)
    for c in('the word is ','the words ','the word ','what is ','the word s '):
        if h.startswith(c):h=h[len(c):];break
    w=[norm(t)]+SAME.get(norm(t),'').split();return max(difflib.SequenceMatcher(None,q.replace(' ',''),h.replace(' ','')).ratio() for q in w),h
L=[]
for f in glob.glob(D+'/log*.txt'):
    for l in open(f,encoding='utf8'):
        r,v,_,key,t,h=l.rstrip('\n').split('\t')
        if float(r)<.8 and len(t)<14 and key[0]=='f' and norm(t) and t[-1] not in'.!?':L.append((key,t))
print('проверяем',len(L),flush=True);n=0;bad=[]
for key,t in L:
    x=subprocess.run(['ffmpeg','-loglevel','error','-i',f'{D}/{key}.ogg','-f','f32le','-ac','1','-ar',str(sr),'-'],capture_output=True).stdout;now=score(t,np.frombuffer(x,np.float32))
    if now[0]>=.99:continue
    p=phon(k,t);best=(now[0]+.04,now[1],None)
    for v,q,s in(('bf_emma',p+'.',.8),('bf_emma',p+',',.9),('bf_emma',p+'!',.88),('bf_isabella',p+'.',.85),('bf_alice',p+'.',.88),('bf_lily',p+'.',.88),('af_heart',p+'.',.9)):
        a,_=k.create(q,voice=v,speed=s,is_phonemes=True);a=trim(np.asarray(a),sr);r,h=score(t,a)
        if r>best[0]:best=(r,h,a,v)
        if r>=.99:break
    if best[2] is not None:
        subprocess.run(['ffmpeg','-loglevel','error','-y','-f','s16le','-ar',str(sr),'-ac','1','-i','-','-c:a','libvorbis','-q:a','0','-map_metadata','-1','-fflags','+bitexact','-flags:a','+bitexact',f'{D}/{key}.ogg'],input=(best[2]*32767).astype('<i2').tobytes(),check=True);n+=1
    print(f'{now[0]:.2f}→{best[0]:.2f}',t,'|',now[1],'→',best[1],best[3] if best[2] is not None else '',flush=True)
print('заменено',n)
