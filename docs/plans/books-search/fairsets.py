import numpy as np,combine as C
O=C.get(['light','balanced','best'])
L=[('light','whole'),('light','words')]
for name,k in (('small: whole+words',L),('small: +themes',L+[('light','themes')]),
  ('medium: light + bal clause+words',L+[('balanced','clause'),('balanced','words')]),
  ('medium: light+themes + bal clause+words',L+[('light','themes'),('balanced','clause'),('balanced','words')]),
  ('medium: light + bal sum+words',L+[('balanced','sum'),('balanced','words')]),
  ('large: whole+clause',[('best','whole'),('best','clause')]),
  ('large: best+clause',[('best','best'),('best','clause')]),
  ('large: whole+clause + light',L+[('best','whole'),('best','clause')])):
    a,b,w,_,_=C.fair(O,k); print(f'{name:42} first {a:.1f} top3 {b:.1f} worst {w:.0f}')
