# toglie davvero il separatore (6 byte) da un TS, riempiendo il campo di adattamento: il file resta della stessa misura
import sys
b=bytearray(open(sys.argv[1],'rb').read()); c=0
for i in range(0,len(b),188):
    if (((b[i+1]&31)<<8)|b[i+2])!=256 or not b[i+1]&0x40: continue
    af=(b[i+3]>>4)&3; o=i+4+(1+b[i+4] if af&2 else 0); es=o+9+b[o+8]
    if bytes(b[es:es+5])!=b'\0\0\0\1\x09': continue
    if b[o+4] or b[o+5]:
        n=((b[o+4]<<8)|b[o+5])-6; b[o+4]=n>>8; b[o+5]=n&255
    hdr=bytes(b[o:es]); rest=bytes(b[es+6:i+188])
    if af&2: ad=bytes(b[i+4:o])+b'\xff'*6; ad=bytes([ad[0]+6])+ad[1:]
    else: ad=bytes([5,0])+b'\xff'*4; b[i+3]|=0x20
    n=ad+hdr+rest; assert len(n)==184; b[i+4:i+188]=n; c+=1
open(sys.argv[2],'wb').write(b); print(sys.argv[2],'separatori tolti',c)
