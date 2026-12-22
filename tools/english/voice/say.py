"""Озвучка «Котоглиша»: say.py say.txt out N K — кусок N из K. Голоса Kokoro (Apache 2.0), проверка на слух — распознавателем речи."""
import sys,os,re,io,subprocess,difflib,numpy as np
from kokoro_onnx import Kokoro
FIX=[(r'^close$','klˈəʊs','klˈəʊz'),(r'Close (the|your)','klˈəʊs','klˈəʊz'),(r'^increase$',None,'ɪŋkɹˈiːs'),(r'^decrease$',None,'dɪkɹˈiːs'),(r'^record$',None,'ɹɪkˈɔːd'),(r'^extract$',None,'ɪkstɹˈakt'),(r'^estimate$',None,'ˈɛstɪmˌeɪt'),(r'^resume$',None,'ɹˈɛzjuːmˌeɪ'),
 (r'^transfer$',None,'tɹansfˈɜː'),(r'^articulate$',None,'ɑːtˈɪkjʊlət'),(r'^contrast with$','kˈɒntɹast','kəntɹˈast'),(r'^import$',None,'ˈɪmpɔːt'),(r'Shh','ˌɛsˌeɪtʃˈeɪtʃ','ʃːː'),(r'used to','jˈuːzd tə','jˈuːst tə'),(r'use to','jˈuːz tə','jˈuːs tə')]
VO={'f':'bf_emma','m':'bm_george'};ALT={'f':'bf_isabella','m':'bm_fable'}
def phon(k,t):
    p=k.tokenizer.phonemize(t,'en-gb')
    for r,a,b in FIX:
        if re.search(r,t):p=p.replace(a,b) if a else b
    return p
def trim(a,sr):
    n=int(.01*sr);e=np.sqrt(np.convolve(a**2,np.ones(n)/n,'same'));th=max(.004,e.max()*.018);i=np.nonzero(e>th)[0]
    if not len(i):return a
    a=a[max(0,i[0]-int(.03*sr)):min(len(a),i[-1]+int(.09*sr))].copy();f=int(.012*sr);a[:f]*=np.linspace(0,1,f);a[-f*3:]*=np.linspace(1,0,f*3)
    act=e[e>th];a*=.105/np.sqrt((act**2).mean());m=np.abs(a).max();return a*(.93/m) if m>.93 else a
def norm(t):
    t=t.lower().replace('colour','color').replace("'",'');return ' '.join(re.findall('[a-z0-9]+',t))
def main():
    src,out,N,K=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]);os.makedirs(out,exist_ok=True)
    L=[l.rstrip('\n').split('\t') for l in open(src,encoding='utf8')][N::K]
    k=Kokoro('kokoro-v1.0.onnx','voices-v1.0.bin');import sherpa_onnx,glob
    d=glob.glob('sherpa-onnx-*parakeet*')[0]+'/';asr=sherpa_onnx.OfflineRecognizer.from_transducer(encoder=d+'encoder.int8.onnx',decoder=d+'decoder.int8.onnx',joiner=d+'joiner.int8.onnx',tokens=d+'tokens.txt',num_threads=4,model_type='nemo_transducer')
    def hear(a,sr):
        s=asr.create_stream();z=np.zeros(int(.35*sr),np.float32);s.accept_waveform(sr,np.concatenate([z,a.astype(np.float32),z]));asr.decode_stream(s);return s.result.text
    log=open(f'{out}/log{N}.txt','w',encoding='utf8')
    for key,v,t in L:
        p=phon(k,t);short=len(t)<14;best=None
        for voice,sp,q in((VO[v],.86 if short else .94,p),(VO[v],.78 if short else .88,p+'.'),(ALT[v],.86 if short else .94,p+'.'),('bf_emma',.8,p+'!')):
            a,sr=k.create(q,voice=voice,speed=sp,is_phonemes=True);a=trim(np.asarray(a),sr);h=hear(a,sr);r=difflib.SequenceMatcher(None,norm(t).replace(' ',''),norm(h).replace(' ','')).ratio()
            if best is None or r>best[0]+.08:best=(r,a,sr,h,voice)
            if r>(.82 if short else .9):break
        r,a,sr,h,voice=best;pcm=(a*32767).astype('<i2').tobytes()
        subprocess.run(['ffmpeg','-loglevel','error','-y','-f','s16le','-ar',str(sr),'-ac','1','-i','-','-c:a','libvorbis','-q:a','0','-map_metadata','-1','-fflags','+bitexact','-flags:a','+bitexact',f'{out}/{key}.ogg'],input=pcm,check=True)
        log.write(f'{r:.2f}\t{voice}\t{len(a)/sr:.2f}\t{key}\t{t}\t{h}\n');log.flush()
if __name__=='__main__':main()
