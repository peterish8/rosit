import {it,expect,vi} from "vitest";
import {letter} from "../worker/letters";
it("requires a valid session and shaped output and respects the rate limit",async()=>{
  const run=vi.fn().mockResolvedValueOnce({choices:[{message:{content:"Sea\nI saw the sea."}}]}).mockResolvedValue({});
  const env={CONVEX_URL:"",AI:{run},LIMIT:{limit:vi.fn().mockResolvedValue({success:true})}};
  const request=()=> {
    const body=JSON.stringify({words:"I saw the sea.",voice:0,requestId:crypto.randomUUID()});
    return new Request("https://example.org/letter",{method:"POST",headers:{authorization:"Bearer fake","content-length":String(body.length)},body});
  };
  expect((await letter(request(),env,async()=>{throw Error()})).status).toBe(401);
  expect(run).not.toHaveBeenCalled();
  const call=()=>letter(request(),env,async()=>{});
  expect((await call()).status).toBe(200);
  expect((await call()).status).toBe(502);
  env.LIMIT.limit.mockResolvedValue({success:false});
  expect((await call()).status).toBe(429);
  expect(run).toHaveBeenCalledTimes(2);
});
