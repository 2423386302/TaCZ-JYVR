#version 150
uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform vec2 Direction;
uniform float Strength;
in vec2 texCoord;
out vec4 fragColor;
vec3 sampleScene(vec2 uv){return texture(Sampler0,clamp(uv,TexelSize*.5,vec2(1.0)-TexelSize*.5)).rgb;}
void main(){
    float radius=max(4.0,min(1.0/TexelSize.x,1.0/TexelSize.y)*0.008);
    if(Strength<=0.001){fragColor=vec4(sampleScene(texCoord),1.0);return;}
    // Dense separable Gaussian. Pair adjacent texels with linear filtering;
    // widely spaced copies of tiny bright projectiles would look like extra bullets.
    float sigma=clamp(Strength*radius*.35,.1,6.0);
    vec3 color=sampleScene(texCoord);
    float total=1.0;
    for(int i=1;i<=17;i+=2){
        if(float(i)>ceil(3.0*sigma))break;
        float a=float(i),b=a+1.0;
        float wa=exp(-.5*a*a/(sigma*sigma)),wb=exp(-.5*b*b/(sigma*sigma));
        float weight=wa+wb;
        if(weight<0.00001)continue;
        vec2 d=Direction*TexelSize*((a*wa+b*wb)/weight);
        color+=(sampleScene(texCoord+d)+sampleScene(texCoord-d))*weight;
        total+=2.0*weight;
    }
    fragColor=vec4(color/total,1.0);
}
