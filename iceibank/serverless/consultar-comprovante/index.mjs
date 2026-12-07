import { S3Client, GetObjectCommand } from '@aws-sdk/client-s3';
import { DynamoDBClient } from '@aws-sdk/client-dynamodb';
import { DynamoDBDocumentClient, GetCommand } from '@aws-sdk/lib-dynamodb';

const BUCKET = process.env.BUCKET || 'iceibank-comprovantes';
const TABELA = process.env.TABELA || 'comprovantes';
const ENDPOINT = process.env.AWS_ENDPOINT_URL;

const s3 = new S3Client({ forcePathStyle: Boolean(ENDPOINT) });
const dynamo = DynamoDBDocumentClient.from(new DynamoDBClient({}));

function responder(status, corpo) {
  return {
    statusCode: status,
    headers: { 'Content-Type': 'application/json; charset=utf-8' },
    body: JSON.stringify(corpo),
  };
}

async function lerDoS3(txId) {
  try {
    const objeto = await s3.send(new GetObjectCommand({ Bucket: BUCKET, Key: `comprovantes/${txId}.json` }));
    return JSON.parse(await objeto.Body.transformToString());
  } catch (erro) {
    if (erro.name === 'NoSuchKey') return null;
    throw erro;
  }
}

export async function handler(event) {
  const txId = event.pathParameters?.txId?.trim();
  if (!txId) return responder(400, { erro: 'Informe o txId: GET /comprovantes/{txId}.' });

  try {
    const { Item: indice } = await dynamo.send(new GetCommand({ TableName: TABELA, Key: { txId } }));
    if (!indice) return responder(404, { erro: `Nenhum comprovante para a transação ${txId}.`, txId });

    const comprovante = await lerDoS3(txId);
    if (!comprovante) return responder(200, { ...indice, observacao: 'Comprovante completo indisponível no S3; dados do índice.' });
    return responder(200, comprovante);
  } catch (erro) {
    console.error('falha ao consultar', txId, erro);
    return responder(500, { erro: 'Não foi possível consultar o comprovante agora.' });
  }
}
