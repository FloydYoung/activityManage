// 以百分之一为单位解析数量和单价，与服务端 HALF_UP 一致。
export function scaled(value) {
  const s=String(value??'').trim()
  if (!/^\d{1,16}(\.\d{1,2})?$/.test(s)) return null
  const [whole,part='']=s.split('.')
  return BigInt(whole)*100n+BigInt(part.padEnd(2,'0'))
}
export function line(row) {
  const q=scaled(row.quantity),p=scaled(row.unitPrice)
  return !q || p===null ? null : (q*p+50n)/100n
}
export const money=n=>n===null?'—':String(n/100n)+'.'+String(n%100n).padStart(2,'0')
