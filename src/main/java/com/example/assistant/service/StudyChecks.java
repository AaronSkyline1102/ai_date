package com.example.assistant.service;

import java.math.BigInteger;
import java.util.*;
import java.util.regex.Pattern;

/** Checks only fully recognized equalities. Does not grade proofs or infer absent values. */
final class StudyChecks {
    private StudyChecks() {}
    private static final String MATRIX="\\\\begin\\{[pb]?matrix}([0-9+&\\\\\\s-]+)\\\\end\\{[pb]?matrix}";
    private static final Pattern PRODUCT=Pattern.compile(MATRIX+"\\s*\\*?\\s*"+MATRIX+"\\s*=\\s*"+MATRIX);
    private static final Pattern DET=Pattern.compile("\\\\begin\\{vmatrix}([0-9+&\\\\\\s-]+)\\\\end\\{vmatrix}\\s*=\\s*([+-]?\\d{1,20})");
    private static final Pattern LEVEL=Pattern.compile("^###\\s+(.{1,45})[（(](\\d{1,3})\\s*分[）)]$");
    private static final Pattern SCORE=Pattern.compile("(\\d{1,3}(?:\\.5)?)\\s*分");
    private static final Pattern ARITH=Pattern.compile("([0-9+*/(). -]{1,120})=([0-9+*/(). -]{1,120})");
    private static final Pattern FORMULA=Pattern.compile("\\\\\\[(.{1,2500}?)\\\\]|\\$\\$(.{1,2500}?)\\$\\$",Pattern.DOTALL);
    private final List<String> errors=new ArrayList<>();
    private int verified;

    static String review(String text) {
        var check=new StudyChecks();
        check.scores(text);
        var m=FORMULA.matcher(text);
        while(m.find()) {
            String eq=(m.group(1)==null?m.group(2):m.group(1)).strip().replace('−','-')
                    .replace("×","*").replace("÷","/").replace("\\times","*").replace("\\cdot","*")
                    .replace("\\,","").replace("\\;","").replace("\\quad","").replaceFirst("[。.,，]$","");
            try { check.equality(eq); }
            catch(IllegalArgumentException|ArithmeticException ignored){ /* not a supported expression */ }
        }
        if(check.verified==0 && check.errors.isEmpty()) return text;
        String report="\n\n> 自动复核：已通过 "+check.verified+" 项可识别的数值等式或分值检查。未核验其余推导。";
        for(String error:check.errors.stream().limit(8).toList()) report+="\n> 请复查："+error;
        return text+report;
    }

    private void scores(String text) {
        String name="";
        int expected=0;
        for(String raw:text.split("\\R")) {
            String line=raw.strip().replaceFirst("^>\\s*","");
            var title=LEVEL.matcher(line);
            if(line.matches("^#{1,2} .*|^###\\s+第?\\d+.*")) expected=0;
            if(title.matches()) {
                name=title.group(1); expected=Integer.parseInt(title.group(2));
            } else if(expected>0 && line.matches("^(建议评分|评分细则|评分标准)[：:].+")) {
                var parts=SCORE.matcher(line);
                double sum=0;
                int count=0;
                while(parts.find()) {sum+=Double.parseDouble(parts.group(1));count++;}
                if(count>0 && !line.contains("每") && !line.contains("扣") && !line.matches(".*(共|合计|总计|满分|另计|任选).*")) {
                    if(sum==expected) verified++;
                    else errors.add(name+" 标注 "+expected+" 分，评分项合计 "+sum+" 分。");
                }
                expected=0;
            }
        }
    }

    private void equality(String eq) {
        var det=DET.matcher(eq);
        var product=PRODUCT.matcher(eq);
        var numbers=ARITH.matcher(eq);
        if(det.matches()) {
            BigInteger actual=determinant(matrix(det.group(1)));
            if(actual.equals(new BigInteger(det.group(2)))) verified++;
            else errors.add("行列式计算得到 "+actual+"，文中为 "+det.group(2)+"。");
        } else if(product.matches()) {
            var a=matrix(product.group(1));var b=matrix(product.group(2));var c=matrix(product.group(3));
            if(a[0].length!=b.length || a.length!=c.length || b[0].length!=c[0].length) {
                errors.add("矩阵乘法的行列数不匹配。");return;
            }
            for(int i=0;i<c.length;i++) for(int j=0;j<c[i].length;j++) {
                BigInteger v=BigInteger.ZERO;
                for(int k=0;k<b.length;k++) v=v.add(a[i][k].multiply(b[k][j]));
                if(!v.equals(c[i][j])) {
                    errors.add("矩阵乘积第 "+(i+1)+" 行第 "+(j+1)+" 列应为 "+v+"，文中为 "+c[i][j]+"。");return;
                }
            }
            verified++;
        } else if(numbers.matches()) {
            var left=new Arithmetic(numbers.group(1)).read();
            var right=new Arithmetic(numbers.group(2)).read();
            if(left.multiplyDenominator(right).equals(right.multiplyDenominator(left))) verified++;
            else errors.add("算式 "+eq+" 两边不相等。");
        }
    }

    private static BigInteger[][] matrix(String data) {
        String[] rows=data.strip().split("\\\\\\\\");
        if(rows.length==0 || rows.length>6) throw new IllegalArgumentException();
        var a=new BigInteger[rows.length][];
        for(int i=0;i<rows.length;i++) {
            String[] cells=rows[i].split("&",-1);
            if(cells.length>6 || (i>0 && cells.length!=a[0].length)) throw new IllegalArgumentException();
            a[i]=new BigInteger[cells.length];
            for(int j=0;j<cells.length;j++) {
                if(!cells[j].strip().matches("[+-]?\\d{1,12}")) throw new IllegalArgumentException();
                a[i][j]=new BigInteger(cells[j].strip());
            }
        }
        return a;
    }

    private static BigInteger determinant(BigInteger[][] a) {
        int n=a.length;
        if(n!=a[0].length) throw new IllegalArgumentException();
        if(n==1) return a[0][0];
        BigInteger sum=BigInteger.ZERO;
        for(int j=0;j<n;j++) {
            BigInteger[][] minor=new BigInteger[n-1][n-1];
            for(int i=1;i<n;i++) for(int k=0;k<n-1;k++) minor[i-1][k]=a[i][k<j?k:k+1];
            var term=a[0][j].multiply(determinant(minor));
            sum=j%2==0 ? sum.add(term) : sum.subtract(term);
        }
        return sum;
    }

    private record Fraction(BigInteger n,BigInteger d) {
        Fraction { if(d.signum()==0) throw new ArithmeticException(); }
        BigInteger multiplyDenominator(Fraction other){return n.multiply(other.d);}
        Fraction add(Fraction b){return new Fraction(multiplyDenominator(b).add(b.multiplyDenominator(this)),d.multiply(b.d));}
        Fraction negate(){return new Fraction(n.negate(),d);}
        Fraction multiply(Fraction b){return new Fraction(n.multiply(b.n),d.multiply(b.d));}
    }

    private static final class Arithmetic {
        private final String s;
        private int i;
        Arithmetic(String s){this.s=s;}
        boolean take(char c){
            while(i<s.length() && s.charAt(i)==' ') i++;
            if(i>=s.length()||s.charAt(i)!=c) return false;
            i++;return true;
        }
        Fraction read(){
            Fraction x=sum();
            if(i!=s.length()) throw new IllegalArgumentException();
            return x;
        }
        Fraction sum(){
            Fraction x=term();
            while(true) {
                if(take('+')) x=x.add(term());
                else if(take('-')) x=x.add(term().negate());
                else return x;
            }
        }
        Fraction term(){
            Fraction x=value();
            while(true){
                if(take('*')) x=x.multiply(value());
                else if(take('/')) {var b=value();x=x.multiply(new Fraction(b.d,b.n));}
                else return x;
            }
        }
        Fraction value(){
            if(take('-')) return value().negate();
            if(take('(')){ var x=sum();if(!take(')')) throw new IllegalArgumentException();return x; }
            int start=i;
            while(i<s.length() && (Character.isDigit(s.charAt(i))||s.charAt(i)=='.')) i++;
            var decimal=new java.math.BigDecimal(s.substring(start,i));
            return new Fraction(decimal.unscaledValue(),BigInteger.TEN.pow(decimal.scale()));
        }
    }
}
